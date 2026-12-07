import { BadRequestException, Injectable } from '@nestjs/common';
import {
  BackendWalletAsset,
  SOLANA_JAP_MINT,
  WALLET_ASSET_REGISTRY,
  formatRawUnits,
} from './wallet-assets.registry';
import { SolanaJapService, isValidSolanaAddress } from '../solana/solana-jap.service';

export interface WalletAddressesQuery {
  solanaAddress?: string;
  ethereumAddress?: string;
  polygonAddress?: string;
  bitcoinAddress?: string;
}

export interface WalletAssetBalanceResponse {
  assetId: string;
  symbol: string;
  name: string;
  network: string;
  chainId: number;
  standard: string;
  mintOrContractAddress: string | null;
  tokenProgramId?: string;
  decimals: number;
  rawBalance: string;
  formattedBalance: string;
  enabled: boolean;
  verified: boolean;
  statusNote?: string;
}

@Injectable()
export class WalletBalanceService {
  constructor(private readonly solanaJapService: SolanaJapService) {}

  async listAssets(): Promise<Array<BackendWalletAsset & { verified: boolean }>> {
    const solJapMint = await this.solanaJapService.verifyOfficialJapMint(SOLANA_JAP_MINT).catch(() => null);
    return WALLET_ASSET_REGISTRY.map((asset) => {
      if (asset.id === 'sol_jap') {
        return {
          ...asset,
          standard: solJapMint?.standard ?? asset.standard,
          fixedDecimals: solJapMint?.verified ? solJapMint.decimals : asset.fixedDecimals,
          enabled: Boolean(solJapMint?.verified),
          verified: Boolean(solJapMint?.verified),
          statusNote: solJapMint?.verified ? 'Mint verified on Solana Mainnet' : solJapMint?.verificationReason,
        };
      }
      return { ...asset, verified: asset.enabled };
    });
  }

  async fetchBalances(addresses: WalletAddressesQuery): Promise<WalletAssetBalanceResponse[]> {
    const assets = await this.listAssets();
    const results: WalletAssetBalanceResponse[] = [];

    for (const asset of assets) {
      if (!asset.enabled) {
        results.push({
          assetId: asset.id,
          symbol: asset.symbol,
          name: asset.name,
          network: asset.network,
          chainId: asset.chainId,
          standard: asset.standard,
          mintOrContractAddress: asset.mintOrContractAddress,
          decimals: asset.fixedDecimals ?? 0,
          rawBalance: '0',
          formattedBalance: '0.00',
          enabled: false,
          verified: false,
          statusNote: asset.statusNote ?? 'Asset disabled',
        });
        continue;
      }

      if (asset.id === 'sol_jap') {
        if (!addresses.solanaAddress || !isValidSolanaAddress(addresses.solanaAddress)) {
          results.push({
            assetId: asset.id,
            symbol: asset.symbol,
            name: asset.name,
            network: asset.network,
            chainId: asset.chainId,
            standard: asset.standard,
            mintOrContractAddress: asset.mintOrContractAddress,
            decimals: asset.fixedDecimals ?? 0,
            rawBalance: '0',
            formattedBalance: '0.00',
            enabled: asset.enabled,
            verified: asset.verified,
            statusNote: 'Solana wallet address required',
          });
          continue;
        }
        const snap = await this.solanaJapService.getSolanaJapBalance(addresses.solanaAddress);
        results.push({
          assetId: asset.id,
          symbol: asset.symbol,
          name: asset.name,
          network: asset.network,
          chainId: asset.chainId,
          standard: asset.standard,
          mintOrContractAddress: snap.mintAddress,
          tokenProgramId: snap.tokenProgramId,
          decimals: snap.decimals,
          rawBalance: snap.rawBalance,
          formattedBalance: snap.formattedBalance,
          enabled: true,
          verified: snap.verified,
        });
        continue;
      }

      if (asset.network === 'Solana' && addresses.solanaAddress) {
        const rawBalance = await this.fetchSolanaGenericBalance(
          addresses.solanaAddress,
          asset.mintOrContractAddress,
        );
        const decimals = asset.fixedDecimals ?? 9;
        results.push({
          assetId: asset.id,
          symbol: asset.symbol,
          name: asset.name,
          network: asset.network,
          chainId: asset.chainId,
          standard: asset.standard,
          mintOrContractAddress: asset.mintOrContractAddress,
          decimals,
          rawBalance: rawBalance.toString(),
          formattedBalance: formatRawUnits(rawBalance, decimals),
          enabled: true,
          verified: true,
        });
        continue;
      }

      if ((asset.network === 'Ethereum' || asset.network === 'Polygon') && (asset.network === 'Ethereum' ? addresses.ethereumAddress : addresses.polygonAddress)) {
        const owner = asset.network === 'Ethereum' ? addresses.ethereumAddress! : addresses.polygonAddress!;
        const { rawBalance, decimals } = await this.fetchEvmBalance(
          asset.network,
          owner,
          asset.mintOrContractAddress,
          asset.fixedDecimals ?? 18,
        );
        results.push({
          assetId: asset.id,
          symbol: asset.symbol,
          name: asset.name,
          network: asset.network,
          chainId: asset.chainId,
          standard: asset.standard,
          mintOrContractAddress: asset.mintOrContractAddress,
          decimals,
          rawBalance: rawBalance.toString(),
          formattedBalance: formatRawUnits(rawBalance, decimals),
          enabled: true,
          verified: true,
        });
        continue;
      }

      if (asset.network === 'Bitcoin' && addresses.bitcoinAddress) {
        const rawBalance = await this.fetchBitcoinSatoshis(addresses.bitcoinAddress);
        results.push({
          assetId: asset.id,
          symbol: asset.symbol,
          name: asset.name,
          network: asset.network,
          chainId: asset.chainId,
          standard: asset.standard,
          mintOrContractAddress: null,
          decimals: 8,
          rawBalance: rawBalance.toString(),
          formattedBalance: formatRawUnits(rawBalance, 8),
          enabled: true,
          verified: true,
        });
        continue;
      }

      results.push({
        assetId: asset.id,
        symbol: asset.symbol,
        name: asset.name,
        network: asset.network,
        chainId: asset.chainId,
        standard: asset.standard,
        mintOrContractAddress: asset.mintOrContractAddress,
        decimals: asset.fixedDecimals ?? 0,
        rawBalance: '0',
        formattedBalance: '0.00',
        enabled: asset.enabled,
        verified: asset.verified,
        statusNote: 'Address not supplied for network',
      });
    }

    return results;
  }

  private async fetchSolanaGenericBalance(owner: string, mint: string | null): Promise<bigint> {
    if (!isValidSolanaAddress(owner)) throw new BadRequestException('Invalid Solana address.');
    const rpcUrl = process.env.SOLANA_RPC_URL ?? 'https://api.mainnet-beta.solana.com';
    const method = mint ? 'getTokenAccountsByOwner' : 'getBalance';
    const params = mint
      ? [owner, { mint }, { encoding: 'jsonParsed', commitment: 'confirmed' }]
      : [owner, { commitment: 'confirmed' }];
    const res = await fetch(rpcUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
    });
    if (!res.ok) return 0n;
    const body = (await res.json()) as { result?: Record<string, unknown> };
    if (!mint) {
      return BigInt(String(body.result?.value ?? '0'));
    }
    const list = (body.result?.value as Array<Record<string, unknown>> | undefined) ?? [];
    let sum = 0n;
    for (const item of list) {
      const account = item.account as Record<string, unknown> | undefined;
      const data = account?.data as Record<string, unknown> | undefined;
      const parsed = data?.parsed as Record<string, unknown> | undefined;
      const info = parsed?.info as Record<string, unknown> | undefined;
      const tokenAmount = info?.tokenAmount as Record<string, unknown> | undefined;
      const raw = String(tokenAmount?.amount ?? '0');
      if (/^\d+$/.test(raw)) sum += BigInt(raw);
    }
    return sum;
  }

  private async fetchEvmBalance(
    network: 'Ethereum' | 'Polygon',
    owner: string,
    contract: string | null,
    fallbackDecimals: number,
  ): Promise<{ rawBalance: bigint; decimals: number }> {
    const rpcUrl =
      network === 'Ethereum'
        ? (process.env.ETHEREUM_RPC_URL ?? 'https://ethereum-rpc.publicnode.com')
        : (process.env.POLYGON_RPC_URL ?? 'https://polygon-bor-rpc.publicnode.com');

    if (!contract) {
      const res = await fetch(rpcUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          jsonrpc: '2.0',
          id: 1,
          method: 'eth_getBalance',
          params: [owner, 'latest'],
        }),
      });
      if (!res.ok) return { rawBalance: 0n, decimals: fallbackDecimals };
      const body = (await res.json()) as { result?: string };
      return {
        rawBalance: body.result ? BigInt(body.result) : 0n,
        decimals: fallbackDecimals,
      };
    }

    const paddedOwner = owner.toLowerCase().replace(/^0x/, '').padStart(64, '0');
    const balData = `0x70a08231${paddedOwner}`;
    const [balRes, decRes] = await Promise.all([
      fetch(rpcUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          jsonrpc: '2.0',
          id: 1,
          method: 'eth_call',
          params: [{ to: contract, data: balData }, 'latest'],
        }),
      }),
      fetch(rpcUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          jsonrpc: '2.0',
          id: 2,
          method: 'eth_call',
          params: [{ to: contract, data: '0x313ce567' }, 'latest'],
        }),
      }),
    ]);

    const balJson = balRes.ok ? ((await balRes.json()) as { result?: string }) : {};
    const decJson = decRes.ok ? ((await decRes.json()) as { result?: string }) : {};
    const decimals =
      decJson.result && decJson.result !== '0x' ? Number(BigInt(decJson.result)) : fallbackDecimals;
    const rawBalance =
      balJson.result && balJson.result !== '0x' ? BigInt(balJson.result) : 0n;
    return { rawBalance, decimals };
  }

  private async fetchBitcoinSatoshis(address: string): Promise<bigint> {
    const res = await fetch(`https://blockstream.info/api/address/${encodeURIComponent(address)}`);
    if (!res.ok) return 0n;
    const data = (await res.json()) as {
      chain_stats?: { funded_txo_sum?: number; spent_txo_sum?: number };
    };
    const funded = BigInt(data.chain_stats?.funded_txo_sum ?? 0);
    const spent = BigInt(data.chain_stats?.spent_txo_sum ?? 0);
    return funded > spent ? funded - spent : 0n;
  }
}
