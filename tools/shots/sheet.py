"""Puts several pictures on one sheet, to look at them together (needs pillow).

python3 tools/shots/sheet.py out.jpg <columns> <width of each> a.png b.png ...
"""
import sys
from PIL import Image

out, cols, width, *names = sys.argv[1:]
cols, width = int(cols), int(width)
pics = [Image.open(n).convert("RGB") for n in names]
pics = [p.resize((width, p.height * width // p.width), Image.LANCZOS) for p in pics]
height = max(p.height for p in pics)
rows = (len(pics) + cols - 1) // cols
sheet = Image.new("RGB", (cols * (width + 8), rows * (height + 8)), "#8a8f99")
for i, p in enumerate(pics):
    sheet.paste(p, ((i % cols) * (width + 8), (i // cols) * (height + 8)))
sheet.save(out)
