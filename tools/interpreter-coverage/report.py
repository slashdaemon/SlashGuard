"""Print how often FreeType's interpreter entry points ran, from one gcov JSON report (run.sh)."""
import json
import sys

WATCH = [
    "TT_Load_Glyph",          # control: glyphs were loaded at all
    "tt_size_init_bytecode",  # sets up the interpreter for a size
    "tt_size_run_fpgm",       # runs the font program
    "tt_size_run_prep",       # runs the control-value program
    "TT_Run_Context",         # runs a glyph program
    "TT_RunIns",              # the bytecode interpreter loop itself
]

data = json.load(open(sys.argv[1]))
counts = {f["name"]: f["execution_count"] for file in data["files"] for f in file["functions"]}
mode = sys.argv[2]
print(f"  {mode:8}", "  ".join(f"{n}={counts.get(n, 'absent')}" for n in WATCH))
handlers = sum(v for k, v in counts.items() if k.startswith("Ins_"))
print(f"  {mode:8} every Ins_* instruction handler combined={handlers}")
