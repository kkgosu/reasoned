"""Project pinned LearnHarness TS prompt constants into Android assets; no source edits/network."""
from pathlib import Path
import json
import re

root = Path(__file__).resolve().parents[1]
source = (root / 'app/src/main/assets/learnharness/src/agent/subagents/extraction.ts').read_text(encoding='utf-8')
preamble = re.search(r'export const SESSION_PREAMBLE =(.+?);', source, re.S).group(1)
preamble = ''.join(json.loads(s) for s in re.findall(r'"(?:[^"\\]|\\.)*"', preamble))
anchor = json.loads(re.search(r'export const SESSION_MESSAGE_ID_RULE\s*=\s*("(?:[^"\\]|\\.)*")', source).group(1))
core = source.split('export const EXTRACTION_CORE = {', 1)[1].split('} as const;', 1)[0]
sections = dict(re.findall(r'(\w+): `(.*?)`', core, re.S))
assert set(sections) == {'entailment', 'knowledge', 'standalone', 'continuation', 'submission'}
extractor = source.split('export const EXTRACTOR_INSTRUCTIONS =', 1)[1].split('export const NOTES_EXTRACTOR_INSTRUCTIONS =', 1)[0]
goal, selection = re.search(r'SESSION_PREAMBLE,\s*`(.*?)`,\s*`(.*?)`,', extractor, re.S).groups()
composition = re.search(r'function composeExtractionInstructions\(.*?\n}', source, re.S).group(0)
template = composition.split('return `', 1)[1].split('`;', 1)[0]
values = {'preamble': preamble, 'goal': goal, 'selection': selection,
          **{f'EXTRACTION_CORE.{name}': text for name, text in sections.items()}}
assert set(re.findall(r'\$\{([^}]+)}', template)) == set(values)
assert all('\\' not in text and '${' not in text for text in values.values())
extractor = re.sub(r'\$\{([^}]+)}', lambda match: values[match.group(1)], template).replace(r'\n', '\n')
assert extractor.strip() and '${' not in extractor and '\\' not in extractor
assert extractor.endswith(sections['submission'])
auditor = re.search(r'const AUDITOR_INSTRUCTIONS = `(.*?)`;', source, re.S).group(1)
assert '${' not in auditor and '\\' not in auditor
for name, prompt in [('extractor', f'{extractor}\n\n{anchor}'), ('auditor', auditor)]:
    (root / f'app/src/main/assets/agents/{name}.md').write_text(prompt + '\n', encoding='utf-8', newline='\n')
    print(name)
