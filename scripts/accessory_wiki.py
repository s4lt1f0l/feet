"""
Builds src/main/resources/assets/feet/accessories.json (soulbound flags + family lines) from the Hypixel SkyBlock wiki.

Input: wiki_raw.json = {"pages": {title: wikitext}} for every page using Template:Infobox/Accessory, plus the wiki
pages NEU links from its accessories (some use Template:Infobox/Item). The wiki blocks headless fetches: collect it
from a real browser tab on hypixelskyblock.minecraft.wiki with api.php (list=embeddedin, prop=revisions).
NEU items dir (unzipped NEU-REPO items/): maps id-less pages by name, fills soulbound from NEU lore where the wiki page
has no soulbound field, and cross-checks soulbound against NEU lore.

Usage: python scripts/accessory_wiki.py <wiki_raw.json> <neu items dir>
"""
import json, os, re, sys
from datetime import date

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "feet", "accessories.json")
BOXES = ("{{Infobox/Accessory", "{{Infobox/Item")


def infobox(text):
    """Body of the first accessory / item infobox (nested braces respected)."""
    starts = [(text.find(b), b) for b in BOXES if text.find(b) >= 0]
    if not starts:
        return None
    start, box = min(starts)
    depth, i = 0, start
    while i < len(text):
        if text.startswith("{{", i):
            depth += 1; i += 2; continue
        if text.startswith("}}", i):
            depth -= 1; i += 2
            if depth == 0:
                return text[start + len(box):i - 2]
            continue
        i += 1
    return None


def params(body):
    """Top-level |key = value pairs (pipes inside {{ }} / [[ ]] ignored, comments dropped)."""
    body = re.sub(r"<!--.*?-->", "", body, flags=re.S)
    out, depth, cur, parts, i = {}, 0, "", [], 0
    while i < len(body):
        two = body[i:i + 2]
        if two in ("{{", "[["):
            depth += 1; cur += two; i += 2; continue
        if two in ("}}", "]]"):
            depth -= 1; cur += two; i += 2; continue
        if body[i] == "|" and depth == 0:
            parts.append(cur); cur = ""; i += 1; continue
        cur += body[i]; i += 1
    parts.append(cur)
    for p in parts:
        if "=" in p:
            k, v = p.split("=", 1)
            out[k.strip().lower()] = v.strip()
    return out


def names(value):
    """Page / item names from an upgrades_from / upgrades_to / lower_tier / higher_tier value."""
    found = re.findall(r"\[\[([^\]|#]+)", value) + re.findall(r"\{\{(?:Item|Icon|ItemSprite|LI)\|([^}|]+)", value, flags=re.I)
    if not found:
        found = re.split(r"<br\s*/?>|,|\*|\n| or | and ", value)
    return [n.strip().replace("_", " ") for n in found if n.strip()]


def split_list(value):
    return [s.strip() for s in re.split(r"<br\s*/?>|;|\n", value) if s.strip()]


def soulbound(value):
    v = re.sub(r"[^a-z]", "", (value or "").lower())
    if not v or v in ("n", "no", "none", "false"):
        return None
    return "Coop" if v.startswith("co") else "Solo"


def yes(value):
    return (value or "").strip().lower()[:1] in ("y", "t")


def load_neu(folder):
    """NEU accessories: id -> (display name, soulbound from lore)."""
    acc = {}
    for f in os.listdir(folder):
        if not f.endswith(".json"):
            continue
        d = json.load(open(os.path.join(folder, f), encoding="utf-8"))
        lore = [re.sub("§.", "", l) for l in d.get("lore", [])]
        if not any("ACCESSORY" in l for l in lore[-2:]):
            continue
        sb = "Coop" if any("Co-op Soulbound" in l for l in lore) else "Solo" if any("Soulbound" in l for l in lore) else None
        acc[d["internalname"]] = (re.sub("§.", "", d.get("displayname", "")).strip(), sb)
    return acc


def main():
    raw = json.load(open(sys.argv[1], encoding="utf-8"))
    pages = raw.get("pages") or raw["data"]["result"]["pages"]
    neu = load_neu(sys.argv[2])
    neu_by_name = {name.lower(): iid for iid, (name, _) in neu.items()}

    # One entry per infobox tab; a tab can list several ids (Campfire Badge, Ring of Love).
    tabs = []
    for title, text in pages.items():
        body = infobox(text)
        if body is None:
            continue
        p = params(body)
        suffixes = sorted({int(m.group(1)) for k in p for m in [re.match(r"[a-z_]+?(\d+)$", k)] if m} | {1})
        for n in suffixes:
            s = "" if n == 1 else str(n)
            slots = [re.sub(r"\.png$", "", v, flags=re.I).lstrip("*").strip() for v in split_list(p.get("slot" + s, ""))]
            ids = [i.upper() for i in split_list(p.get("id" + s, "")) if re.fullmatch(r"[A-Za-z0-9_:\-]+", i)]
            if not ids:  # no id or a name in the id field (Four-leaf Clover, Ethologist Artifact): match by NEU name
                for nm in split_list(p.get("id" + s, "")) + slots + ([title] if n == 1 else []):
                    if nm.lower() in neu_by_name:
                        ids = [neu_by_name[nm.lower()]]
                        break
            if not ids:
                continue
            item_names = [[] for _ in ids]
            for i, nm in enumerate(slots if len(slots) == len(ids) else []):
                item_names[i].append(nm)
            if len(ids) == 1:
                item_names[0] += slots + [v for v in (p.get("image" + s), p.get("name" + s)) if v]
                if n == 1:
                    item_names[0].append(title)
            tabs.append({
                "ids": ids, "names": item_names, "page": title, "n": n,
                "soulbound": soulbound(p.get("soulbound" + s)),
                "has_soulbound": bool((p.get("soulbound" + s) or "").strip()),
                "from": names(p.get("upgrades_from" + s, "") + "\n" + p.get("lower_tier" + s, "")),
                "to": names(p.get("upgrades_to" + s, "") + "\n" + p.get("higher_tier" + s, "")),
                "upgradeable": yes(p.get("upgradeable" + s) or p.get("upgradable" + s)),
            })

    by_name = {}
    for t in tabs:
        for iid, nms in zip(t["ids"], t["names"]):
            for nm in nms:
                by_name.setdefault(re.sub(r"\.png$", "", nm, flags=re.I).strip().lower(), iid)
    for nm, iid in neu_by_name.items():
        by_name.setdefault(nm, iid)

    # Family edges: lower tier -> higher tier.
    edges = set()
    def link(a, b):
        if a != b:
            edges.add((a, b))
    for t in tabs:
        for nm in t["to"]:
            if nm.lower() in by_name:
                link(t["ids"][-1], by_name[nm.lower()])
        for nm in t["from"]:
            if nm.lower() in by_name:
                link(by_name[nm.lower()], t["ids"][0])
        if t["upgradeable"]:  # ids listed in one tab are its tiers (Ring of Love 0..9)
            for a, b in zip(t["ids"], t["ids"][1:]):
                link(a, b)
    # Tabs on one page are tiers of one line, in tab order (Odger's Tooth: Bronze -> Silver -> Gold -> Diamond).
    by_page = {}
    for t in tabs:
        by_page.setdefault(t["page"], []).append(t)
    for page_tabs in by_page.values():
        page_tabs.sort(key=lambda t: t["n"])
        for a, b in zip(page_tabs, page_tabs[1:]):
            if a["upgradeable"]:
                link(a["ids"][-1], b["ids"][0])

    # Connected components, ordered lower -> higher tier.
    parent = {}
    def root(x):
        while parent.get(x, x) != x:
            x = parent[x]
        return x
    for a, b in edges:
        ra, rb = root(a), root(b)
        if ra != rb:
            parent[ra] = rb
    groups = {}
    for a, b in edges:
        groups.setdefault(root(a), set()).update((a, b))
    families = []
    for members in groups.values():
        indeg = {m: 0 for m in members}
        for a, b in edges:
            if a in members:
                indeg[b] += 1
        order, ready = [], sorted(m for m in members if indeg[m] == 0)
        while ready:
            m = ready.pop(0); order.append(m)
            for a, b in sorted(edges):
                if a == m:
                    indeg[b] -= 1
                    if indeg[b] == 0:
                        ready.append(b)
        order += sorted(members - set(order))  # cycle (bad wiki data): keep members, unordered
        families.append(order)
    families.sort(key=lambda f: f[0])

    sb = {iid: t["soulbound"] for t in tabs if t["soulbound"] for iid in t["ids"]}
    # Wiki page without a soulbound field (Soul Campfire Badge): fall back to NEU lore "* Soulbound *".
    silent = {iid for t in tabs if not t["has_soulbound"] for iid in t["ids"]}
    neu_fallback = sorted(iid for iid in silent if neu.get(iid, (None, None))[1] and iid not in sb)
    for iid in neu_fallback:
        sb[iid] = neu[iid][1]
    out = {
        "source": "https://hypixelskyblock.minecraft.wiki (Infobox/Accessory, Infobox/Item); regenerate with scripts/accessory_wiki.py",
        "generated": date.today().isoformat(),
        "soulbound": dict(sorted(sb.items())),
        "families": families,
    }
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, indent=1)
        f.write("\n")
    wiki_ids = {iid for t in tabs for iid in t["ids"]}
    print(f"{len(by_page)} pages, {len(wiki_ids)} accessories, {len(sb)} soulbound, {len(families)} families -> {os.path.normpath(OUT)}")

    print("Soulbound from NEU lore (no wiki field):", neu_fallback)
    print("Unresolved upgrade names:", sorted({(t["page"], nm) for t in tabs for nm in t["from"] + t["to"] if nm.lower() not in by_name}))
    neu_sb = {iid: v[1] for iid, v in neu.items() if v[1]}
    print("Soulbound in NEU lore, not in output:", sorted(set(neu_sb) - set(sb)))
    print("Soulbound on wiki, not in NEU lore:", sorted(set(sb) - set(neu_sb)))
    print("Solo/Coop differ:", sorted(i for i in set(sb) & set(neu_sb) if sb[i] != neu_sb[i]))
    print("NEU accessories missing on wiki:", sorted(set(neu) - wiki_ids))


main()
