"""Check resolved dependency versions against OSV. No credentials or APK upload."""
import json, pathlib, re, subprocess, time, urllib.request
out=pathlib.Path("audit")
out.mkdir(exist_ok=True)
report=(out/"dependencies.txt").read_text()
if re.search(r"\bFAILED\b", report):
    raise SystemExit("Unresolved Gradle dependencies; audit incomplete")
resolved={}
for line in report.splitlines():
    if " (c)" in line:
        continue
    m=re.search(r"(?:\+---|\\---) ([\w.\-]+:[\w.\-]+)(?::([^\s]+))?(?: -> ([^\s]+))?",line)
    if m and (m[3] or m[2]):
        resolved[m[1]]=m[3] or m[2]
if len(resolved)<20:
    raise SystemExit("Dependency inventory unexpectedly small")
labels=[f"{p}:{v}" for p,v in sorted(resolved.items())]
queries=[{"package":{"ecosystem":"Maven","name":p},"version":v} for p,v in sorted(resolved.items())]
for repo,tag in [("https://github.com/FFmpeg/FFmpeg.git","n7.1.6"),("https://chromium.googlesource.com/webm/libwebp","v1.5.0")]:
    ref="refs/tags/"+tag
    rows=subprocess.check_output(["git","ls-remote",repo,ref,ref+"^{}"],text=True,timeout=60).splitlines()
    tags={r.split()[1]:r.split()[0] for r in rows}
    commit=tags.get(ref+"^{}",tags.get(ref))
    if not commit or not re.fullmatch(r"[0-9a-f]{40}",commit):
        raise SystemExit("Cannot resolve native source revision "+tag)
    labels.append(repo+" "+tag+" "+commit)
    queries.append({"commit":commit})
results=[]
for start in range(0,len(queries),50):
    batch=queries[start:start+50]
    for attempt in range(3):
        try:
            req=urllib.request.Request("https://api.osv.dev/v1/querybatch",data=json.dumps({"queries":batch}).encode(),headers={"Content-Type":"application/json"})
            with urllib.request.urlopen(req,timeout=45) as r:
                part=json.load(r)["results"]
            if len(part)!=len(batch) or any(p.get("next_page_token") for p in part):
                raise ValueError("Incomplete OSV response")
            results.extend(part)
            break
        except Exception:
            if attempt==2: raise
            time.sleep(5*(attempt+1))
rows=[{"component":label,"query":q,"advisories":r.get("vulns",[])} for label,q,r in zip(labels,queries,results)]
(out/"osv-report.json").write_text(json.dumps(rows,indent=2))
hits=[row for row in rows if row["advisories"]]
print(f"OSV queried {len(rows)} resolved components; {len(hits)} with matched advisories.")
for row in hits:
    print(row["component"],", ".join(a["id"] for a in row["advisories"]))
print("No match is not evidence of absence; database coverage and native build applicability require review.")
if hits: raise SystemExit("Known vulnerability matches require triage before release")
