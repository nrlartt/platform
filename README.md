# Platform

[![Platform, live Solana markets on Android](brand/platform-banner.svg)](https://platformapp.up.railway.app/)

**See what is moving on Solana from your Android home screen.** Platform turns liquidity pools into a live 3D skyline. Tap a tower to inspect its pool, use Radar to find market activity, and save the pools you follow to My District.

[Download the signed APK](https://github.com/nrlartt/platform/releases/download/v1.0.7/platform-v1.0.7.apk) · [Watch the 1:56 demo](https://platformapp.up.railway.app/#demo) · [Release notes and checksums](https://github.com/nrlartt/platform/releases/tag/v1.0.7) · [dApp Store package](https://github.com/nrlartt/platform/releases/download/v1.0.7/Platform-dApp-Store.zip)

## A look around

| Android home screen | Radar Alpha | Wallpaper Studio | My District |
| --- | --- | --- | --- |
| <img src="docs/screenshots/home.webp" width="210" alt="Platform live skyline and Radar widget on the Android home screen"> | <img src="docs/screenshots/radar.webp" width="210" alt="Radar Alpha shows recent pool activity and liquidity"> | <img src="docs/screenshots/studio.webp" width="210" alt="Porcelain Dawn wallpaper preview and style controls"> | <img src="docs/screenshots/district.webp" width="210" alt="My District watchlist signed with a Solana wallet"> |

- **Live wallpaper.** Tower height follows 24-hour trading volume, footprint follows liquidity, and window color follows price movement. Tap a tower in the app or live wallpaper to open its exact pool. New pools get visible scaffolding, and watched pools can show a violet rooftop light. **Settings → Reduce motion** keeps the scene still while signals remain available in the City list.
- **Radar and widget.** Alpha groups a shortlist by recent activity, with the observed metrics behind each signal. Explore ranks movers, new pools and activity, and searches by symbol, name, token mint or pool address. The Android widget shows market breadth, the highest-volume pool and its 24-hour price change. Its title opens Radar and its pool row opens the matching chart.
- **Portfolio skyline.** After connecting a Mainnet wallet, choose **City → Portfolio**. Platform matches SOL and token accounts to public prices on the device. Up to 36 towers show relative value among matched assets. If none match, the market stays visible. The optional wallpaper view lasts for the session and omits asset names and balances.
- **Pool details and My District.** Inspect hourly closes, liquidity, trading activity and available risk fields. Copy full addresses to verify a pool elsewhere or share an attributed pool card. Save pools in My District and sign the current watchlist from your Solana wallet.

[Powered by CoinGecko API](https://www.coingecko.com/en/api/) · [GeckoTerminal](https://www.geckoterminal.com/) · [Weather by Open-Meteo](https://open-meteo.com/)

## Install and try the wallet flow

Use Android 8.0 or newer with OpenGL ES 3.0 and a [compatible wallet](https://wallets.solanamobile.com/). Download the [signed Mainnet APK](https://github.com/nrlartt/platform/releases/download/v1.0.7/platform-v1.0.7.apk) on your device or install it with ADB.

```sh
adb install -r platform-v1.0.7.apk
```

1. Open **Platform**, let the first snapshot load, then tap a tower or select a pool in **Radar**. In pool details, tap **Add to district**.
2. Open **District → Connect wallet** and approve the Solana Mainnet connection in your wallet.
3. Tap **Sign my district** and approve the message. This off-chain signature costs no SOL. Editing the watchlist clears the signature.
4. In **City**, switch to **Portfolio** to view priced assets. Select **Use on wallpaper** to show relative tower sizes for this session.
5. Open **Styles → Set as wallpaper** and apply a style with the Android picker. Return to **City → Add Radar widget** and confirm the launcher prompt.

An optional public memo is a separate Mainnet transaction. It requires SOL for the network fee and explicit wallet approval. See the [walkthrough](docs/demo-script.md) and [release checklist](docs/release-checklist.md).

## Wallpaper Studio

Choose **Platform Violet**, **Golden Harbor**, **Blueprint**, **Midnight**, **Neon Night** or **Porcelain Dawn**. Style changes apply to the preview and any active Platform live wallpaper. Availability on the lock screen and launcher tap behavior depend on the device.

The **Seeker collection** contains **Pacific Coast**, **Alpine Lake**, **Aurora Fjord** and **Eclipse Atlas**. Anyone can preview them. Applying one requires a verified Seeker Genesis Token or a positive SKR balance in the connected wallet. Both checks appear in **Settings → Seeker perks**.

**Local weather** adapts lighting and visual effects to conditions and solar times in a selected city. Find a city by name or use approximate location when prompted. **Forget saved area** clears the stored area. The app leaves the selected style’s sky in place when weather is unavailable. Weather data is provided by Open-Meteo and city names by GeoNames. The free Open-Meteo service is intended for evaluation and noncommercial use. [Open-Meteo licensing](https://open-meteo.com/en/licence) · [GeoNames](https://www.geonames.org/)

## Run from source

Use JDK 21, Android SDK Platform 37.0, and Node.js 22.18 or newer. The native Kotlin and Jetpack Compose foundation was scaffolded with `npx solana-mobile@latest create` and the [official `kotlin-compose-minimal` template](https://github.com/solana-mobile/templates/tree/44efac78c3391a896c84e4521917995bc7f057cf/mobile/kotlin-compose-minimal).

Clone the repository and start the Node proxy:

```sh
git clone https://github.com/nrlartt/platform.git
cd platform/proxy
npm ci
cp .env.example .env
npm start
```

On Windows, use `Copy-Item .env.example .env`. The [environment template](proxy/.env.example) accepts `COINGECKO_API_KEY` for a paid key or `COINGECKO_DEMO_API_KEY` for a Demo key. Leaving both blank uses public GeckoTerminal pool data and public CoinGecko global data. Store production credentials in the host’s secret store. The Android client receives the proxy URL and market data.

In a second terminal, from the repository root:

```sh
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Use `gradlew.bat` in PowerShell. The debug APK reaches the host at `http://10.0.2.2:8787` from the emulator. Release builds use HTTPS. Set `PLATFORM_PROXY_URL` before building to use a different HTTPS proxy. On Windows, `scripts/release.ps1` builds a signed APK using the private signing key stored under the current user’s local application data.

The proxy runs as a Node service on Railway or as a Cloudflare Worker. Run `npm run check` and `npm test` from `proxy/`. For site builds, signing and store distribution, see the [website build guide](site/README.md), [release checklist](docs/release-checklist.md) and [Publisher Portal instructions](docs/publisher-portal.md).

## How CoinGecko API is used

| Data | Endpoint | What it powers |
| --- | --- | --- |
| Trending, new and ranked Solana pools | `/onchain/networks/solana/trending_pools`, `/new_pools`, `/pools` | Featured towers, construction scaffolds, market breadth and Radar’s pool catalog. |
| Filtered pools | `/onchain/pools/megafilter` | Additional qualifying pools when the configured plan supports the endpoint. |
| Pool search and lookup | `/onchain/search/pools`, `/onchain/networks/solana/tokens/{address}/pools` | Finds matches beyond the cached catalog and resolves selected or watched pools. |
| Token information and sampled trades | `/onchain/networks/solana/tokens/{address}/info`, `/onchain/networks/solana/pools/{pool}/trades` | Available risk fields and recent large buys that can trigger a roof light. |
| Price history | `/onchain/networks/solana/pools/{pool}/ohlcv/hour`, `/coins/{id}/ohlc` | Hourly pool closes, with an explicitly labeled aggregate coin chart when pool history is unavailable. |
| Global market data | `/global`, `/global/fear_and_greed_chart` | Updates market sentiment and its accent tint independently of local weather. |

The skyline uses up to 40 featured pools, and Radar’s catalog uses up to 120. Alpha uses fresh observations and labels saved data. The app saves the last valid city and Radar snapshots on disk. The proxy caches city data for 90 seconds, the catalog for three minutes and token metadata for 30 minutes. The wallpaper, widget, Radar, charts and shared pool cards credit the providers for the metrics they display. [Live city response](https://platform-api-production-cffd3f9a.up.railway.app/city) · [CoinGecko API reference](https://docs.coingecko.com/reference/endpoint-overview) · [Attribution guide](https://brand.coingecko.com/resources/attribution-guide)

## How Solana Mobile is used

- **Wallet authorization.** Seeker Connect uses Mobile Wallet Adapter to connect a supported Android wallet and approve messages. My District stores a signature for the current watchlist, account and Mainnet identifier on the device. The production API publishes Digital Asset Links for Platform’s release certificate. [Mobile Wallet Adapter](https://docs.solanamobile.com/android-native/using_mobile_wallet_adapter) · [Digital Asset Links](https://platform-api-production-cffd3f9a.up.railway.app/.well-known/assetlinks.json)
- **Seeker eligibility.** Platform reads Solana Mainnet account data to verify Seeker Genesis Token group and metadata pointers or an official SKR token balance. The checks control which styles can be applied. [Seeker Genesis Token](https://docs.solanamobile.com/solana-mobile-stack/seeker-genesis-token) · [SKR](https://docs.solanamobile.com/solana-mobile-stack/skr)
- **Native Android surfaces.** A `WallpaperService` and the Compose preview share the OpenGL ES 3 renderer. Drawing pauses when the wallpaper is hidden. The widget uses Android’s AppWidget API, and WorkManager handles background refreshes.

```mermaid
flowchart LR
    Markets[CoinGecko and GeckoTerminal] --> Proxy[Market proxy and cache]
    Proxy --> Android[Android store and local snapshot]
    Android --> City[3D skyline and live wallpaper]
    Android --> Radar[Radar and home screen widget]
    City --> Pool[Pool details and My District]
    Radar --> Pool
    Pool --> MWA[Seeker Connect and Mobile Wallet Adapter]
    MWA --> Wallet[Solana wallet]
    Mainnet[Solana Mainnet RPC] --> Local[On-device portfolio matching]
    Android --> Local
    Local --> City
```

See the [architecture decisions](docs/decisions.md) and [model export notes](app/src/main/assets/models/README.md) for implementation details. In the app, **Settings → Legal** contains the full [privacy policy](https://platformapp.up.railway.app/privacy.html) and [Terms of Service](https://platformapp.up.railway.app/terms.html) for offline reading.

## Development timeline

- **December 8, 2026.** Built the native wallpaper and 3D market scene, the CoinGecko proxy and wallet-signed watchlists.
- **December 9–10.** Added the Radar widget, searchable pool discovery, Alpha signals, weather-driven scenes, SKR and Seeker Genesis Token eligibility, and provider-specific credits.
- **December 11.** Released Platform with the redesigned Android interface, package identity, product site and distribution assets. Version 1.0.1 added offline legal documents. Version 1.0.2 moved the product and legal pages to `platformapp.up.railway.app`.
- **December 12–13.** Added the opt-in Portfolio skyline, made Solana Mainnet the only wallet network, replaced the rain renderer and updated the Radar widget for compact launcher cells. Recorded the connection and off-chain signature on an Android emulator with Solana Mobile Fake Wallet.
