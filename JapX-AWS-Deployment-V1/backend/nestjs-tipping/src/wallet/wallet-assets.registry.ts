export const SOLANA_TOKEN_PROGRAM_ID = 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA';
export const SOLANA_TOKEN_2022_PROGRAM_ID = 'TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb';
export const SOLANA_ASSOCIATED_TOKEN_PROGRAM_ID = 'ATokenGPvbdGVxr1b2hvZbsiqW5xWH25efTNsLJA8knL';
export const SOLANA_JAP_MINT = 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz';

export type NetworkId = 'Bitcoin' | 'Ethereum' | 'Solana' | 'Polygon';
export type TokenStandard = 'Native UTXO' | 'Native' | 'ERC-20' | 'SPL Token' | 'Token-2022';

export interface BackendWalletAsset {
  id: string;
  name: string;
  symbol: string;
  network: NetworkId;
  chainId: number;
  standard: TokenStandard;
  mintOrContractAddress: string | null;
  fixedDecimals: number | null;
  decimalsDynamic: boolean;
  enabled: boolean;
  statusNote?: string;
}

export const WALLET_ASSET_REGISTRY: ReadonlyArray<BackendWalletAsset> = [
  {
    id: 'btc_native',
    name: 'Bitcoin',
    symbol: 'BTC',
    network: 'Bitcoin',
    chainId: 0,
    standard: 'Native UTXO',
    mintOrContractAddress: null,
    fixedDecimals: 8,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'eth_native',
    name: 'Ethereum',
    symbol: 'ETH',
    network: 'Ethereum',
    chainId: 1,
    standard: 'Native',
    mintOrContractAddress: null,
    fixedDecimals: 18,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'sol_native',
    name: 'Solana',
    symbol: 'SOL',
    network: 'Solana',
    chainId: 101,
    standard: 'Native',
    mintOrContractAddress: null,
    fixedDecimals: 9,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'pol_native',
    name: 'Polygon',
    symbol: 'POL',
    network: 'Polygon',
    chainId: 137,
    standard: 'Native',
    mintOrContractAddress: null,
    fixedDecimals: 18,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'eth_jap',
    name: 'Japcoin',
    symbol: 'JAP',
    network: 'Ethereum',
    chainId: 1,
    standard: 'ERC-20',
    mintOrContractAddress: '0x372cefcddf87ddb5e1d5de8399a47afda2d8e189',
    fixedDecimals: null,
    decimalsDynamic: true,
    enabled: true,
  },
  {
    id: 'sol_jap',
    name: 'Japcoin',
    symbol: 'JAP',
    network: 'Solana',
    chainId: 101,
    standard: 'SPL Token',
    mintOrContractAddress: SOLANA_JAP_MINT,
    fixedDecimals: null,
    decimalsDynamic: true,
    enabled: true,
  },
  {
    id: 'polygon_jap',
    name: 'Japcoin',
    symbol: 'JAP',
    network: 'Polygon',
    chainId: 137,
    standard: 'ERC-20',
    mintOrContractAddress: null,
    fixedDecimals: null,
    decimalsDynamic: false,
    enabled: false,
    statusNote: 'Contract not deployed on Polygon',
  },
  {
    id: 'eth_usdt',
    name: 'Tether',
    symbol: 'USDT',
    network: 'Ethereum',
    chainId: 1,
    standard: 'ERC-20',
    mintOrContractAddress: '0xdAC17F958D2ee523a2206206994597C13D831ec7',
    fixedDecimals: 6,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'polygon_usdt',
    name: 'Tether',
    symbol: 'USDT',
    network: 'Polygon',
    chainId: 137,
    standard: 'ERC-20',
    mintOrContractAddress: '0xc2132D05D31c914a87C6611C10748AEb04B58e8F',
    fixedDecimals: 6,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'sol_usdt',
    name: 'Tether',
    symbol: 'USDT',
    network: 'Solana',
    chainId: 101,
    standard: 'SPL Token',
    mintOrContractAddress: 'Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB',
    fixedDecimals: 6,
    decimalsDynamic: true,
    enabled: true,
  },
  {
    id: 'eth_usdc',
    name: 'USD Coin',
    symbol: 'USDC',
    network: 'Ethereum',
    chainId: 1,
    standard: 'ERC-20',
    mintOrContractAddress: '0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48',
    fixedDecimals: 6,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'polygon_usdc',
    name: 'USD Coin',
    symbol: 'USDC',
    network: 'Polygon',
    chainId: 137,
    standard: 'ERC-20',
    mintOrContractAddress: '0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359',
    fixedDecimals: 6,
    decimalsDynamic: false,
    enabled: true,
  },
  {
    id: 'sol_usdc',
    name: 'USD Coin',
    symbol: 'USDC',
    network: 'Solana',
    chainId: 101,
    standard: 'SPL Token',
    mintOrContractAddress: 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v',
    fixedDecimals: 6,
    decimalsDynamic: true,
    enabled: true,
  },
];

export function formatRawUnits(rawAmount: bigint, decimals: number): string {
  if (rawAmount <= 0n) return '0.00';
  const base = 10n ** BigInt(decimals);
  const whole = rawAmount / base;
  const frac = (rawAmount % base).toString().padStart(decimals, '0');
  const trimmedFrac = frac.replace(/0+$/, '');
  const minFrac = trimmedFrac.length >= 2 ? trimmedFrac.slice(0, 6) : frac.slice(0, 2);
  return decimals === 0 ? whole.toString() : `${whole.toString()}.${minFrac}`;
}
