"""Validate the distributable default catalog without calling streaming services."""
import collections
import pathlib
import re
import sys
from urllib.parse import urlsplit

path = pathlib.Path(sys.argv[1])
lines = path.read_text(encoding="utf-8").splitlines()
assert lines[0] == "#EXTM3U" and len(lines) > 3 and len(lines) % 2 == 1
names, ids, urls = set(), set(), set()
countries = {"BR": "Brasil", "AR": "Argentina", "MX": "México"}
tallies = collections.Counter()
for info, url in zip(lines[1::2], lines[2::2], strict=True):
    assert info.startswith("#EXTINF:-1 ") and "," in info
    meta, name = info.rsplit(",", 1)
    attrs = dict(re.findall(r'([\w-]+)="([^"]*)"', meta))
    cid, country = attrs["tvg-id"], attrs["tvg-country"]
    assert countries[country] == attrs["group-title"] and cid.split("@")[0].endswith("." + country.lower())
    src = urlsplit(url)
    assert src.scheme == "https" and src.hostname and src.username is None and not src.query
    key = (country, name.casefold().strip())
    normalized_id = cid.split("@", 1)[0].casefold()
    assert name.strip() and key not in names and normalized_id not in ids and url not in urls
    names.add(key)
    ids.add(normalized_id)
    urls.add(url)
    tallies[country] += 1
assert set(tallies) == set(countries)
assert 0 < tallies["AR"] <= 5 and 0 < tallies["MX"] <= 5
print("Bundled catalog:", " · ".join(f"{countries[co]} {tallies[co]}" for co in countries))
