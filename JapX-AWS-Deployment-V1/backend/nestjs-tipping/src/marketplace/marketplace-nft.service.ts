import { BadRequestException, ForbiddenException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { MarketplaceRepository } from './marketplace.repository';
import { MarketplaceUploadService } from './marketplace-upload.service';
import { MarketplaceNftRecord, NftMetadataPayload } from './marketplace.types';

export interface MintMarketplaceNftDto {
  listingId: string;
  network: 'Polygon' | 'Ethereum' | 'Solana';
  tokenStandard: 'ERC-721' | 'ERC-1155' | 'SPL-NFT';
  contractAddress?: string;
  ownerWalletAddress: string;
  mintTxHash?: string;
  tokenId?: string;
  metadataUri?: string;
  collectionName?: string;
  attributes?: Array<{ trait_type: string; value: string }>;
  contentHash: string;
  licenceReference?: string;
}

export interface VerifiedOnChainNftProof {
  confirmed: boolean;
  network: string;
  contractAddress: string;
  tokenId: string;
  ownerAddress: string;
  txHash: string;
  blockNumber: number;
}

export type NftChainVerifier = (input: {
  network: 'Polygon' | 'Ethereum' | 'Solana';
  tokenStandard: 'ERC-721' | 'ERC-1155' | 'SPL-NFT';
  contractAddress: string;
  mintTxHash: string;
  expectedOwner: string;
  expectedTokenId?: string;
}) => Promise<VerifiedOnChainNftProof>;

// Standard ERC-721 Transfer(address,address,uint256) & ERC-1155 TransferSingle(address,address,address,uint256,uint256) topics
const ERC721_TRANSFER_TOPIC =
  '0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef';
const ERC1155_TRANSFER_SINGLE_TOPIC =
  '0xc3d58168c5ae7397731d063d5bbf3d657854427343f4c083240f7aacaa2d0f62';

@Injectable()
export class MarketplaceNftService {
  private readonly nftChainVerifier: NftChainVerifier;

  constructor(
    private readonly repository: MarketplaceRepository,
    private readonly uploadService: MarketplaceUploadService,
    nftChainVerifier?: NftChainVerifier,
  ) {
    this.nftChainVerifier = nftChainVerifier ?? ((args) => this.defaultVerifyNftOnChain(args));
  }

  getConfiguredContracts(): Array<{
    network: string;
    tokenStandard: string;
    contractAddress: string;
    configured: boolean;
  }> {
    const entries = [
      {
        network: 'Polygon',
        tokenStandard: 'ERC-721',
        contractAddress: process.env.POLYGON_ERC721_CONTRACT?.trim() ?? '',
      },
      {
        network: 'Polygon',
        tokenStandard: 'ERC-1155',
        contractAddress: process.env.POLYGON_ERC1155_CONTRACT?.trim() ?? '',
      },
      {
        network: 'Ethereum',
        tokenStandard: 'ERC-721',
        contractAddress: process.env.ETHEREUM_ERC721_CONTRACT?.trim() ?? '',
      },
      {
        network: 'Ethereum',
        tokenStandard: 'ERC-1155',
        contractAddress: process.env.ETHEREUM_ERC1155_CONTRACT?.trim() ?? '',
      },
      {
        network: 'Solana',
        tokenStandard: 'SPL-NFT',
        contractAddress: process.env.SOLANA_NFT_COLLECTION?.trim() ?? '',
      },
    ];
    return entries.map((e) => ({
      ...e,
      configured: e.contractAddress.length > 0,
    }));
  }

  resolveConfiguredContract(
    network: 'Polygon' | 'Ethereum' | 'Solana',
    tokenStandard: 'ERC-721' | 'ERC-1155' | 'SPL-NFT',
    explicitContract?: string,
  ): string {
    const configured = this.getConfiguredContracts().find(
      (c) => c.network === network && c.tokenStandard === tokenStandard && c.configured,
    );
    const chosen = explicitContract?.trim() || configured?.contractAddress || '';
    if (!chosen) {
      throw new BadRequestException(
        `No verified NFT contract is configured for ${network} (${tokenStandard}). Configure the contract address in environment settings before minting.`,
      );
    }
    if (network === 'Polygon' || network === 'Ethereum') {
      if (!/^0x[a-fA-F0-9]{40}$/.test(chosen)) {
        throw new BadRequestException(`Invalid ${network} contract address: ${chosen}`);
      }
    }
    return chosen;
  }

  async prepareOrVerifyMint(
    creatorUserId: string,
    dto: MintMarketplaceNftDto,
  ): Promise<MarketplaceNftRecord> {
    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (listing.creatorUserId !== creatorUserId) {
      throw new ForbiddenException('Only the listing creator can mint or register an NFT.');
    }
    if (listing.moderationStatus === 'REJECTED' || listing.moderationStatus === 'FLAGGED') {
      throw new ForbiddenException('Cannot mint an NFT for a listing flagged or rejected by moderation.');
    }
    if (!/^[a-fA-F0-9]{64}$/.test(dto.contentHash?.trim() ?? '')) {
      throw new BadRequestException('Valid SHA-256 contentHash is required.');
    }
    if (!dto.ownerWalletAddress?.trim()) {
      throw new BadRequestException('ownerWalletAddress is required.');
    }

    const contractAddress = this.resolveConfiguredContract(
      dto.network,
      dto.tokenStandard,
      dto.contractAddress,
    );
    const licenceReference =
      dto.licenceReference?.trim() || `JAPX-LIC-${listing.id.slice(-10).toUpperCase()}`;

    const metadata: NftMetadataPayload = {
      name: listing.title,
      description: listing.description,
      image: listing.previewImageUrl,
      creator: listing.creatorHandle,
      collection: dto.collectionName?.trim() || 'JapX Verified Creators',
      tokenStandard: dto.tokenStandard,
      attributes: [
        ...(dto.attributes ?? []),
        { trait_type: 'Asset Type', value: listing.assetType },
        { trait_type: 'Licence', value: listing.licenceDisplayLabel },
        { trait_type: 'Network', value: dto.network },
      ],
      contentHash: dto.contentHash.trim().toLowerCase(),
      licenceReference,
      createdAt: new Date().toISOString(),
    };

    const metadataUri =
      dto.metadataUri?.trim() ||
      (await this.uploadService.pinNftMetadata(metadata)).uri;

    // CRITICAL INVARIANT: Never mark NFT as MINTED without confirmed on-chain transaction + tokenId + contract verification
    if (!dto.mintTxHash?.trim()) {
      const prepared: MarketplaceNftRecord = {
        id: `nft_${crypto.randomUUID()}`,
        listingId: listing.id,
        creatorUserId,
        network: dto.network,
        tokenStandard: dto.tokenStandard,
        contractAddress,
        tokenId: null,
        mintStatus: 'PREPARED',
        mintTxHash: null,
        ownerWalletAddress: dto.ownerWalletAddress.trim(),
        metadataUri,
        contentHash: metadata.contentHash,
        licenceReference,
        metadata,
        verifiedBlockNumber: null,
        mintedAt: null,
        createdAt: new Date().toISOString(),
      };
      return this.repository.saveNftRecord(prepared);
    }

    const proof = await this.nftChainVerifier({
      network: dto.network,
      tokenStandard: dto.tokenStandard,
      contractAddress,
      mintTxHash: dto.mintTxHash.trim(),
      expectedOwner: dto.ownerWalletAddress.trim(),
      expectedTokenId: dto.tokenId?.trim(),
    });

    if (!proof.confirmed || !proof.tokenId) {
      throw new BadRequestException(
        'Blockchain NFT mint verification failed: transaction not confirmed or tokenId missing.',
      );
    }

    const minted: MarketplaceNftRecord = {
      id: `nft_${crypto.randomUUID()}`,
      listingId: listing.id,
      creatorUserId,
      network: dto.network,
      tokenStandard: dto.tokenStandard,
      contractAddress: proof.contractAddress,
      tokenId: proof.tokenId,
      mintStatus: 'MINTED',
      mintTxHash: proof.txHash,
      ownerWalletAddress: proof.ownerAddress,
      metadataUri,
      contentHash: metadata.contentHash,
      licenceReference,
      metadata,
      verifiedBlockNumber: proof.blockNumber,
      mintedAt: new Date().toISOString(),
      createdAt: new Date().toISOString(),
    };

    return this.repository.saveNftRecord(minted);
  }

  getNftDetails(tokenOrListingId: string): MarketplaceNftRecord {
    const nft = this.repository.findNftByTokenOrListing(tokenOrListingId);
    if (!nft) {
      throw new BadRequestException(`NFT record ${tokenOrListingId} not found.`);
    }
    return nft;
  }

  private async defaultVerifyNftOnChain(input: {
    network: 'Polygon' | 'Ethereum' | 'Solana';
    tokenStandard: 'ERC-721' | 'ERC-1155' | 'SPL-NFT';
    contractAddress: string;
    mintTxHash: string;
    expectedOwner: string;
    expectedTokenId?: string;
  }): Promise<VerifiedOnChainNftProof> {
    if (input.network === 'Solana') {
      const rpcUrl = process.env.SOLANA_RPC_URL ?? 'https://api.mainnet-beta.solana.com';
      const resp = await fetch(rpcUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          jsonrpc: '2.0',
          id: 1,
          method: 'getTransaction',
          params: [input.mintTxHash, { encoding: 'jsonParsed', maxSupportedTransactionVersion: 0 }],
        }),
      });
      const json = (await resp.json()) as { result?: { slot?: number; meta?: { err?: unknown } } | null };
      if (!json.result || json.result.meta?.err) {
        throw new BadRequestException('Solana NFT mint transaction not confirmed on mainnet.');
      }
      if (!input.expectedTokenId) {
        throw new BadRequestException('Solana NFT mint requires verified tokenId / mint address.');
      }
      return {
        confirmed: true,
        network: 'Solana',
        contractAddress: input.contractAddress,
        tokenId: input.expectedTokenId,
        ownerAddress: input.expectedOwner,
        txHash: input.mintTxHash,
        blockNumber: Number(json.result.slot ?? 0),
      };
    }

    const rpcUrl =
      input.network === 'Polygon'
        ? process.env.POLYGON_RPC_URL ?? 'https://polygon-bor-rpc.publicnode.com'
        : process.env.ETHEREUM_RPC_URL ?? 'https://ethereum-rpc.publicnode.com';

    const receiptResp = await fetch(rpcUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        jsonrpc: '2.0',
        id: 1,
        method: 'eth_getTransactionReceipt',
        params: [input.mintTxHash],
      }),
    });
    const receiptJson = (await receiptResp.json()) as {
      result?: {
        status?: string;
        blockNumber?: string;
        logs?: Array<{ address?: string; topics?: string[]; data?: string }>;
      } | null;
    };

    const receipt = receiptJson.result;
    if (!receipt || receipt.status !== '0x1') {
      throw new BadRequestException(
        `${input.network} mint transaction ${input.mintTxHash} is not confirmed or reverted.`,
      );
    }

    const matchingLog = (receipt.logs ?? []).find((log) => {
      if ((log.address ?? '').toLowerCase() !== input.contractAddress.toLowerCase()) return false;
      const t0 = (log.topics?.[0] ?? '').toLowerCase();
      return input.tokenStandard === 'ERC-721'
        ? t0 === ERC721_TRANSFER_TOPIC && (log.topics?.length ?? 0) >= 4
        : t0 === ERC1155_TRANSFER_SINGLE_TOPIC && (log.topics?.length ?? 0) >= 4;
    });

    if (!matchingLog) {
      throw new BadRequestException(
        `No ${input.tokenStandard} mint Transfer event found from contract ${input.contractAddress} in tx ${input.mintTxHash}.`,
      );
    }

    let derivedTokenId = input.expectedTokenId;
    if (input.tokenStandard === 'ERC-721' && matchingLog.topics?.[3]) {
      derivedTokenId = BigInt(matchingLog.topics[3]).toString(10);
    } else if (input.tokenStandard === 'ERC-1155' && matchingLog.data && matchingLog.data.length >= 66) {
      derivedTokenId = BigInt('0x' + matchingLog.data.slice(2, 66)).toString(10);
    }

    if (!derivedTokenId) {
      throw new BadRequestException('Unable to extract minted tokenId from transaction logs.');
    }
    if (input.expectedTokenId && derivedTokenId !== input.expectedTokenId) {
      throw new BadRequestException(
        `Token ID mismatch: tx minted #${derivedTokenId}, expected #${input.expectedTokenId}.`,
      );
    }

    return {
      confirmed: true,
      network: input.network,
      contractAddress: input.contractAddress,
      tokenId: derivedTokenId,
      ownerAddress: input.expectedOwner,
      txHash: input.mintTxHash,
      blockNumber: receipt.blockNumber ? parseInt(receipt.blockNumber, 16) : 0,
    };
  }
}
