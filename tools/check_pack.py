"""Checks the function pack (ebx-ai-functions/src/main/resources/com/on/ebx/aifunctions/pack/pack-v1.json).

Rules the AI Assistant imposes or that the screens rely on:
- codes and numbers are unique; every function has a name, a category, a description and at least four tests;
- every input is used in the instructions as ${alias}: EBX replaces it with the record's value;
- every output and explanation is named in the instructions: the AI Assistant maps the AI's answer by field name;
- every expectation of a test targets an output or an explanation of the function, and every test gives a value for every input.
Exit code 1 and a list of problems when a rule is broken.
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
UP = os.path.dirname(HERE)
MODULE = UP if os.path.isdir(os.path.join(UP, "src")) else os.path.join(UP, "ebx-ai-functions")
PACK = os.path.join(MODULE, "src/main/resources/com/on/ebx/aifunctions/pack/pack-v1.json")
CATEGORIES = {"STANDARDIZATION", "VALIDATION", "ENRICHMENT", "CLASSIFICATION", "EXTRACTION", "GENERATION", "TRANSLATION", "QUALITY", "MATCHING"}


def main():
    pack = json.load(open(PACK, encoding="utf-8"))
    problems = []
    codes, numbers = set(), set()
    for f in pack["functions"]:
        c = f["code"]
        if c in codes:
            problems.append(f"{c}: code used twice")
        codes.add(c)
        if f.get("number") in numbers:
            problems.append(f"{c}: number {f.get('number')} used twice")
        numbers.add(f.get("number"))
        for key in ("name", "description", "prompt"):
            if not f.get(key):
                problems.append(f"{c}: no {key}")
        if f.get("category") not in CATEGORIES:
            problems.append(f"{c}: unknown category {f.get('category')}")
        aliases = [i["alias"] for i in f["inputs"]]
        for a in aliases:
            if "${" + a + "}" not in f["prompt"]:
                problems.append(f"{c}: input {a} is not used in the instructions")
        outs = list(f["outputs"]) + [v["id"] for v in f.get("virtualOutputs", [])]
        for o in outs:
            if o not in f["prompt"]:
                problems.append(f"{c}: output {o} is not named in the instructions")
        tests = f.get("testCases", [])
        if len(tests) < 4:
            problems.append(f"{c}: {len(tests)} tests (4 at least)")
        for t in tests:
            for a in aliases:
                if a not in t["inputs"]:
                    problems.append(f"{c}/{t['id']}: no value for input {a}")
            for field in t["expected"]:
                if field not in outs:
                    problems.append(f"{c}/{t['id']}: expectation on {field}, which the function does not return")
    for p in problems:
        print(p)
    print(f"{len(pack['functions'])} functions, {sum(len(f.get('testCases', [])) for f in pack['functions'])} tests, {len(problems)} problem(s)")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
