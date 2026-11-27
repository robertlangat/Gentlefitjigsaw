#!/usr/bin/env python3
"""
Turns the in-app Terms of Use and Privacy Policy (Markdown) into two small,
self-contained web pages you can host on your own domain.

Usage:  python3 tools/build_legal_site.py [output-folder]   (default: site/)
Writes: site/terms/index.html, site/privacy/index.html, site/index.html
"""
import html
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEGAL = os.path.join(ROOT, "app", "src", "main", "assets", "legal")

STYLE = """
body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;max-width:46rem;margin:0 auto;padding:2rem 1.25rem;
line-height:1.65;font-size:1.15rem;color:#1e211d;background:#f6f1e7}
h1{font-family:Georgia,serif;color:#2f4532;line-height:1.25}h2{font-family:Georgia,serif;color:#2f4532;margin-top:2rem}
a{color:#2f4532}footer{margin-top:3rem;font-size:.95rem;color:#555}
"""


def inline(text):
    text = html.escape(text)
    return re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", text)


def render(md):
    out, in_list = [], False
    for line in md.splitlines():
        if line.startswith("- "):
            if not in_list:
                out.append("<ul>")
                in_list = True
            out.append(f"<li>{inline(line[2:])}</li>")
            continue
        if in_list:
            out.append("</ul>")
            in_list = False
        if line.startswith("# "):
            out.append(f"<h1>{inline(line[2:])}</h1>")
        elif line.startswith("## "):
            out.append(f"<h2>{inline(line[3:])}</h2>")
        elif line.strip():
            out.append(f"<p>{inline(line)}</p>")
    if in_list:
        out.append("</ul>")
    return "\n".join(out)


def page(title, body):
    return f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>{html.escape(title)}</title>
<style>{STYLE}</style></head><body>{body}<footer>GentleFit Jigsaw</footer></body></html>"""


def main(out):
    for name, title in (("terms", "Terms of Use"), ("privacy", "Privacy Policy")):
        md = open(os.path.join(LEGAL, f"{name}.md")).read()
        os.makedirs(os.path.join(out, name), exist_ok=True)
        with open(os.path.join(out, name, "index.html"), "w") as f:
            f.write(page(f"GentleFit Jigsaw — {title}", render(md)))
    with open(os.path.join(out, "index.html"), "w") as f:
        f.write(page("GentleFit Jigsaw", "<h1>GentleFit Jigsaw</h1><p>A calm jigsaw puzzle game for Android.</p>"
                     '<p><a href="terms/">Terms of Use</a> · <a href="privacy/">Privacy Policy</a></p>'))
    print("wrote", out)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "site"))
