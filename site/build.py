import argparse
import re
import shutil
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile

from PIL import Image, ImageOps


SITE = Path(__file__).resolve().parent
ROOT = SITE.parent
RELEASE_MEDIA = ROOT / ".release" / "platform-media"
DISTRIBUTION = SITE / "dist"


def webp(source: Path, target: Path, max_width: int) -> None:
    with Image.open(source) as image:
        image = image.convert("RGB")
        image.thumbnail((max_width, 2400), Image.Resampling.LANCZOS)
        image.save(target, "WEBP", quality=89, method=6)


def scene_thumbnail(source: Path, target: Path) -> None:
    with Image.open(source) as image:
        thumbnail = ImageOps.fit(image.convert("RGB"), (360, 200), Image.Resampling.LANCZOS, centering=(.5, .42))
        thumbnail.save(target, "WEBP", quality=84)


def render_sections(template: str, sections: dict[str, bool]) -> str:
    for name, present in sections.items():
        pattern = rf"<!-- optional:{name} -->(.*?)<!-- /optional:{name} -->"
        template = re.sub(pattern, lambda match: match[1] if present else "", template, flags=re.DOTALL)
    return template


def build(preview: bool) -> None:
    android_build = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    version = re.search(r'versionName\s*=\s*"(\d+\.\d+\.\d+)"', android_build)
    if version is None:
        raise ValueError("Platform release version is missing")
    tag = f"v{version.group(1)}"
    apk = ROOT / ".release" / tag / f"platform-{tag}.apk"
    if not preview and not apk.is_file():
        raise FileNotFoundError(apk)

    with TemporaryDirectory(prefix=".platform-site-", dir=SITE) as stage_directory:
        stage = Path(stage_directory)
        media = stage / "media"
        media.mkdir()
        for filename in ("privacy.html", "terms.html", "styles.css", "main.js", "OFL-Manrope.txt"):
            shutil.copyfile(SITE / filename, stage / filename)

        assets = ROOT / "app" / "src" / "main"
        shutil.copyfile(assets / "res" / "font" / "manrope.ttf", media / "manrope.ttf")
        shutil.copyfile(ROOT / "brand" / "platform-mark.svg", media / "platform-mark.svg")
        for scene in ("coast", "alpine", "aurora", "eclipse", "porcelain"):
            source = assets / "assets" / "artwork" / f"{scene}.webp"
            webp(source, media / f"{scene}.webp", 1440)
            if scene != "porcelain":
                scene_thumbnail(source, media / f"{scene}-thumb.webp")

        captures = ("home", "radar", "studio", "district")
        screens = {screen: (RELEASE_MEDIA / f"{screen}.png").is_file() for screen in captures}
        for screen, present in screens.items():
            if present:
                webp(RELEASE_MEDIA / f"{screen}.png", media / f"{screen}.webp", 780)

        demo = RELEASE_MEDIA / "platform-demo.mp4"
        captions = RELEASE_MEDIA / "platform-demo.en.vtt"
        poster = RELEASE_MEDIA / "demo-poster.png"
        if demo.is_file():
            shutil.copyfile(demo, media / demo.name)
            if captions.is_file():
                shutil.copyfile(captions, media / captions.name)
            if poster.is_file():
                webp(poster, media / "demo-poster.webp", 1440)
            else:
                shutil.copyfile(media / "eclipse.webp", media / "demo-poster.webp")
        if apk.is_file():
            shutil.copyfile(apk, media / "platform.apk")

        template = (SITE / "index.html").read_text(encoding="utf-8")
        sections = {
            "apk": apk.is_file(),
            "demo": demo.is_file(),
            "gallery": screens["radar"] or screens["district"],
            **screens,
        }
        rendered = render_sections(template.replace("{{version}}", version.group(1)), sections)
        rendered = render_sections(rendered, {"captions": demo.is_file() and captions.is_file()})
        (stage / "index.html").write_text(rendered, encoding="utf-8")

        if DISTRIBUTION.resolve() != SITE / "dist":
            raise ValueError("The build output must be the site's dist directory")
        if DISTRIBUTION.exists():
            shutil.rmtree(DISTRIBUTION)
        shutil.copytree(stage, DISTRIBUTION)

    if not preview:
        RELEASE_MEDIA.mkdir(parents=True, exist_ok=True)
        with ZipFile(RELEASE_MEDIA / "Platform-Site.zip", "w", ZIP_DEFLATED) as archive:
            for file in sorted(DISTRIBUTION.rglob("*")):
                if file.is_file():
                    archive.write(file, file.relative_to(DISTRIBUTION))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Package the Platform product site.")
    parser.add_argument("--preview", action="store_true", help="Build the site without requiring a signed APK.")
    build(parser.parse_args().preview)
