# Platform product site

Run `python site/build.py` from the repository root with Pillow installed. The build reads the signed Android package at `.release/v<version>/platform-v<version>.apk` and writes a static site to `site/dist/`. It also creates `.release/platform-media/Platform-Site.zip` for distribution.

Place current Android screenshots in `.release/platform-media/` as `home.png`, `radar.png`, `studio.png`, or `district.png`. Put the demonstration video there as `platform-demo.mp4`, its cover image as `demo-poster.png`, and its English captions as `platform-demo.en.vtt`. The site includes each asset when available.

Run `python site/build.py --preview` to build without a signed Android package. Then run `python -m http.server 8765 --directory site/dist` and open <http://localhost:8765/>.

To deploy the product site on Railway, put the archive contents in a clean `dist/` directory alongside `Dockerfile`, `default.conf.template` and `railway.toml`. From that staging directory run `railway up . --path-as-root --service platformapp-web`. The public origin is `https://platformapp.up.railway.app/`. Nginx uses the service's `PORT` and returns its health status at `/health`.

The `redirect/` directory is a separate image for `platform-web`. It forwards legacy URLs to the product site, preserving paths and query strings. Deploy it from that directory using `railway up . --path-as-root --service platform-web`.
