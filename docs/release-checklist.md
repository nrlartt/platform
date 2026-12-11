# Platform release checklist

1. Run the Android unit suite and release lint. Verify the proxy with `npm run check` and `npm test`.
2. Build the release APK with `scripts/release.ps1`. Verify its signature, package `com.nrlartt.platform`, native ABIs and SHA-256 digest. Compare its certificate with the API’s `/.well-known/assetlinks.json`. Check that neither the APK nor the published files contain credentials.
3. Install the exact release APK. Check the first market snapshot, a searchable pool chart, provider credits and watchlist additions. Verify the widget opens Radar and the highlighted pool. Apply live wallpaper to the launcher and lock screen on a supported device.
4. Test the wallet flow on Devnet with Fake Wallet. Connect, sign the watchlist, then edit the watchlist and confirm the signature clears. Check the four Seeker styles remain previewable and cannot be applied without eligibility. Test positive eligibility separately on a physical Seeker.
5. Capture the redesigned app and launcher. Keep website previews, APK downloads and store listing assets tied to the verified release. [Product site](https://platform-web-production-52eb1c43.up.railway.app/) · [Releases](https://github.com/nrlartt/platform/releases)
6. For store distribution, prepare the opaque 512×512 icon, 1200×600 banner and 4–8 previews of equal size. Use the published privacy and terms pages and finish the publisher profile. [Solana dApp Store submission guide](https://docs.solanamobile.com/dapp-store/submit-new-app)
