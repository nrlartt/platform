# Platform

![Platform, live Solana markets on Android](brand/platform-banner.svg)

Platform brings live Solana markets to Android. Its interactive skyline maps featured liquidity pools to buildings, while Radar and My District give you a faster way to inspect and follow pools.

[Product site](https://platform-web-production-52eb1c43.up.railway.app/) · [Download Android APK](https://github.com/nrlartt/platform/releases/download/v1.0.1/platform-v1.0.1.apk) · [Watch demo](https://platform-web-production-52eb1c43.up.railway.app/#demo) · [Market API](https://platform-api-production-cffd3f9a.up.railway.app/health)

## What you can do

- Apply a live skyline to the home or lock screen, where supported. Tower height follows 24-hour volume, footprint follows liquidity, and windows reflect price movement. Tap a building to inspect its pool.
- Pin the Platform Radar widget for a view of market breadth and the leading pool. Open Radar for ranked and searchable pools, hourly charts, and recent activity.
- Save a watchlist in My District and sign it with Mobile Wallet Adapter. Editing the watchlist invalidates its signature. Use Devnet for testing, or select Mainnet in Settings for an eligible wallet.
- Choose a wallpaper collection or let local weather and solar time influence the city. Four styles can be previewed freely and applied with a verified Seeker Genesis Token or SKR balance.

## Install

Install the signed Platform APK from [Releases](https://github.com/nrlartt/platform/releases/latest) on Android 8.0+ with OpenGL ES 3.0. For the Devnet wallet flow, install [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases/tag/v2.2.1) on an emulator, then open **My District** in Platform. Add a pool to your watchlist, connect the test wallet, and approve the district message. No SOL is needed to sign a message.

## Screenshots

| Skyline | Radar | Wallpaper Studio | My District |
| --- | --- | --- | --- |
| ![Platform skyline](docs/screenshots/skyline.webp) | ![Platform Radar](docs/screenshots/radar.webp) | ![Platform wallpaper studio](docs/screenshots/studio.webp) | ![Platform My District](docs/screenshots/district.webp) |

## Local development

Use JDK 21, Android SDK Platform 37.0, and Node.js 22.18 or newer. Platform’s native Kotlin and Jetpack Compose foundation was scaffolded with the Solana Mobile CLI using the [official `kotlin-compose-minimal` template](https://github.com/solana-mobile/templates/tree/44efac78c3391a896c84e4521917995bc7f057cf/mobile/kotlin-compose-minimal). To generate a reference copy of that template in a separate directory:

```sh
npx solana-mobile@latest create platform-starter -t kotlin-compose-minimal --skip-git --skip-install --skip-init
```

To run Platform itself, clone this repository and start the market proxy:

```sh
cd proxy
npm ci
cp .env.example .env
npm start
```

`proxy/.env.example` lists the optional CoinGecko credentials. Fill in one key in the ignored `proxy/.env` file, or leave both blank to use public market endpoints. Never put a key in Android resources or the repository. On Windows use `Copy-Item .env.example .env`.

From the repository root in another terminal:

```sh
./gradlew assembleDebug testDebugUnitTest
adb install app/build/outputs/apk/debug/app-debug.apk
```

The emulator debug build uses `http://10.0.2.2:8787`. A release uses the deployed HTTPS API. Set `PLATFORM_PROXY_URL` to use a different HTTPS host. On Windows, `scripts/release.ps1` builds the signed release and stores the signing key under the current user’s local application data.

The proxy supports Node, Railway, and Cloudflare Workers. Set `COINGECKO_API_KEY` or `COINGECKO_DEMO_API_KEY` as a server-side secret when deploying. Run `npm run check` and `npm test` in `proxy/` to verify the server.

## How CoinGecko API is used

Platform uses CoinGecko pool, search, trades, token information, and hourly OHLCV endpoints. Ranked and new pools drive the city and Radar. Pool liquidity and volume determine tower geometry, and price changes determine window colors. When the primary pool chart is unavailable, Platform can display separately labeled aggregate coin candles. Each market surface attributes the provider that supplied its data. [CoinGecko API reference](https://docs.coingecko.com/reference/endpoint-overview)

## How Solana Mobile is used

Platform uses Seeker Connect with Mobile Wallet Adapter to authorize a wallet and sign a district message on Android. Mainnet checks verify the connected address’s Seeker Genesis Token or SKR eligibility. A separate optional memo flow previews the fee before asking a wallet to send an on-chain transaction. The API publishes Digital Asset Links for the release certificate. [Solana Mobile documentation](https://docs.solanamobile.com/android-native/using_mobile_wallet_adapter)

The live wallpaper uses Android’s `WallpaperService` and OpenGL ES 3. Weather comes from [Open-Meteo](https://open-meteo.com/en/licence) and is adapted to the scene. City names are from [GeoNames](https://www.geonames.org/). The free Open-Meteo service is intended for evaluation and noncommercial use.

## Development timeline

- **December 8, 2026:** Built the native wallpaper and 3D market scene, the server-side CoinGecko proxy, and the wallet-signed watchlist.
- **December 9–10:** Added the Radar widget, searchable pool discovery, Alpha signals, weather-driven scenes, SKR and Seeker Genesis Token eligibility, and provider-specific credits.
- **December 11:** Released Platform with its redesigned Android interface, new package identity, product site, and distribution assets. Version 1.0.1 adds offline access to the privacy policy and Terms of Service from Settings.

See the [architecture decisions](docs/decisions.md) and [release checklist](docs/release-checklist.md).
