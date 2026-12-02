#!/usr/bin/env python3
"""Controlla il contrasto WCAG di ogni coppia in tokens.json. Esce con 1 se una coppia è sotto AA (4.5:1)."""
import json, sys

def lum(h):
    h = h.lstrip('#')[:6]
    def ch(c):
        c = int(c, 16) / 255
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = ch(h[0:2]), ch(h[2:4]), ch(h[4:6])
    return 0.2126 * r + 0.7152 * g + 0.0722 * b

def ratio(a, b):
    la, lb = sorted([lum(a), lum(b)], reverse=True)
    return (la + 0.05) / (lb + 0.05)

t = json.load(open(sys.argv[1] if len(sys.argv) > 1 else 'tokens.json'))
c = t['color']
fail = 0
for fg, bg in t['pairs']:
    r = ratio(c[fg]['value'], c[bg]['value'])
    ok = r >= 4.5
    fail += not ok
    print(f"{'OK  ' if ok else 'FAIL'} {fg:>10} su {bg:<8} {r:5.2f}:1")
print(f"\n{len(t['pairs']) - fail}/{len(t['pairs'])} coppie AA")
sys.exit(1 if fail else 0)
