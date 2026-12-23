"""Gera docs/mapa-codigo.md: arquivo -> declarações com nº da linha. Uso: python scripts/gerar_mapa.py [pasta ...]"""
import re, sys
from pathlib import Path

EXCLUIR = {"build", ".gradle", ".idea", ".git", "node_modules", "dist", "venv", ".venv", "__pycache__", ".kotlin"}
KT = re.compile(r"^(\s*)(?:(?:public|private|protected|internal|data|sealed|enum|abstract|open|override|suspend|inline|static|final)\s+)*(class|object|interface|fun)\s+([\w<>.]+)")
PY = re.compile(r"^(\s*)(?:async\s+)?(def|class)\s+(\w+)")
JS = re.compile(r"^(\s*)(?:export\s+)?(?:default\s+)?(?:async\s+)?(function|class)\s+(\w+)")
PADROES = {".kt": KT, ".java": KT, ".py": PY, ".js": JS, ".jsx": JS, ".ts": JS, ".tsx": JS}
GRANDE = 400  # arquivos acima disso listam também declarações aninhadas (indent <= 4)

raizes = [Path(a) for a in sys.argv[1:]] or [Path(p) for p in ("app/src", "src") if Path(p).is_dir()] or [Path(".")]
saida = ["# Mapa do código", "", "> Gerado por `scripts/gerar_mapa.py` (não editar à mão). `[G]` = arquivo grande: dividir ao mexer.", ""]
for raiz in raizes:
    for arq in sorted(raiz.rglob("*")):
        pad = PADROES.get(arq.suffix)
        if not pad or not arq.is_file() or EXCLUIR & set(arq.parts):
            continue
        linhas = arq.read_text(encoding="utf-8", errors="ignore").splitlines()
        limite = 4 if len(linhas) > GRANDE else 0
        decl = []
        for n, ln in enumerate(linhas, 1):
            m = pad.match(ln)
            if m and len(m.group(1)) <= limite:
                decl.append(f"L{n} {m.group(2)} {m.group(3)}")
        marca = " [G]" if len(linhas) > GRANDE else ""
        saida.append(f"- `{arq.as_posix()}` ({len(linhas)}){marca}: " + ("; ".join(decl) if decl else "-"))
Path("docs").mkdir(exist_ok=True)
Path("docs/mapa-codigo.md").write_text("\n".join(saida) + "\n", encoding="utf-8")
print(f"docs/mapa-codigo.md: {len(saida) - 4} arquivos")
