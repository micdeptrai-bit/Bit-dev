import pathlib, re, sys
p = pathlib.Path(".github/workflows/bit-full-merge.yml")
s = p.read_text(encoding="utf-8")
if "extras/fx/apply.py" not in s:
    s, n = re.subn(r"^([ \t]*)run: python3 extras/newyear/apply\.py\n",
        lambda m: m[0] + m[1][:-2] + "- name: Eclipse toggle and avatar lift\n" + m[1] + "run: python3 extras/fx/apply.py\n", s, flags=re.M)
    if n != 1:
        sys.exit("khong thay buoc newyear")
    p.write_text(s, encoding="utf-8")
print("ok")
