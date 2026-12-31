import pathlib, re, sys
p = pathlib.Path(".github/workflows/bit-full-merge.yml")
s = p.read_text(encoding="utf-8")
if "extras/lockplus/apply.py" not in s:
    s, n = re.subn(r"^([ \t]*)run: python3 extras/(?:fx|newyear|xmas|v112|lockv4)/apply\.py\n(?![\s\S]*run: python3 extras/(?:fx|newyear|xmas|v112|lockv4)/apply\.py)",
        lambda m: m[0] + m[1][:-2] + "- name: Lyrics close and shuffle button\n" + m[1] + "run: python3 extras/lockplus/apply.py\n", s, flags=re.M)
    if n != 1: sys.exit("khong thay buoc newyear/fx")
    p.write_text(s, encoding="utf-8")
print("ok")
