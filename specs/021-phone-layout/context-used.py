"""Prints how much of the 1M context window the current Claude Code session uses."""
import glob, json, os

session = os.environ["CLAUDE_CODE_SESSION_ID"]
path = glob.glob(os.path.expanduser(f"~/.claude/projects/*/{session}.jsonl"))[0]
used = 0
for line in open(path):
    d = json.loads(line)
    m = d.get("message")
    if isinstance(m, dict) and m.get("usage") and not d.get("isSidechain"):
        u = m["usage"]
        used = sum(u.get(k, 0) for k in ("input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens"))
print(f"{used} tokens, {used / 10_000:.0f}%")
