"""Discover, retrieve and validate the repository's Markdown knowledge."""

import argparse
from dataclasses import dataclass
from pathlib import Path
import re
import sys


ROOT = Path(__file__).resolve().parent.parent
KNOWLEDGE = ROOT / "knowledge"
IDENTIFIER = r"[A-Za-z][A-Za-z0-9_-]*(?:\.[A-Za-z0-9_-]+)*"
MARKER = re.compile(rf"\s*<!--\s*(SECTION|END_SECTION)\s*:\s*({IDENTIFIER})\s*-->\s*")
MARKER_LIKE = re.compile(r"<!--\s*(?:END[_ -]?SECTION|SECTION)\b|^\s*(?:END_SECTION|SECTION)\s*:", re.I)
HEADING = re.compile(r"\s*#{1,6}\s+(.+?)\s*")


@dataclass
class Section:
    identifier: str
    title: str
    source: str
    line: int
    content: str
    keywords: tuple[str, ...]
    dependencies: tuple[str, ...]
    dependency_line: int

    @property
    def location(self):
        return f"{self.source}:{self.line}"


def read_section(identifier, source, start, lines, issues):
    title = ""
    keywords = ()
    dependencies = ()
    dependency_line = start

    # Only read metadata at the beginning, after the section's initial heading.
    for offset, line in enumerate(lines, start + 1):
        line = line.strip()
        if not line:
            continue
        heading = HEADING.fullmatch(line)
        if not title and heading:
            title = heading.group(1).strip()
        elif title and line.startswith("Keywords:"):
            keywords = tuple(value.strip() for value in line.partition(":")[2].split(",") if value.strip())
        elif title and line.startswith("Dependencies:"):
            dependencies = tuple(value.strip() for value in line.partition(":")[2].split(",") if value.strip())
            dependency_line = offset
        else:
            break

    if not title:
        issues.append(f"{source}:{start}: section {identifier} is missing its title heading")
    return Section(identifier, title, source, start, "\n".join(lines).strip(), keywords, dependencies, dependency_line)


def parse_file(path, source, sections, issues):
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except (OSError, UnicodeError) as error:
        issues.append(f"{source}: unable to read Markdown: {error}")
        return

    opened = []
    outside_reported = False
    for number, line in enumerate(lines, 1):
        match = MARKER.fullmatch(line)
        if match:
            kind, identifier = match.groups()
            outside_reported = False
            if kind == "SECTION":
                if opened:
                    issues.append(f"{source}:{number}: nested section {identifier} inside {opened[-1][0]}")
                opened.append((identifier, number))
            elif not opened:
                issues.append(f"{source}:{number}: closing marker for {identifier} has no opening marker")
            else:
                expected, start = opened.pop()
                if identifier != expected:
                    issues.append(f"{source}:{number}: mismatched closing marker {identifier}; expected {expected} (opened at line {start})")
                    continue
                section = read_section(identifier, source, start, lines[start:number - 1], issues)
                if identifier in sections:
                    issues.append(f"{section.location}: duplicate section {identifier}; first defined at {sections[identifier].location}")
                else:
                    sections[identifier] = section
        elif MARKER_LIKE.search(line):
            issues.append(f"{source}:{number}: malformed section marker")
        elif not opened and line.strip() and not outside_reported:
            issues.append(f"{source}:{number}: content outside a section (missing opening marker)")
            outside_reported = True

    for identifier, start in opened:
        issues.append(f"{source}:{start}: section {identifier} is missing its closing marker")


def load_sections():
    sections = {}
    issues = []
    if not KNOWLEDGE.is_dir():
        return sections, [f"{KNOWLEDGE}: knowledge directory is missing"]

    paths = sorted(path for path in KNOWLEDGE.rglob("*") if path.is_file() and path.suffix.lower() == ".md")
    if not paths:
        return sections, [f"{KNOWLEDGE}: no Markdown files found"]
    for path in paths:
        parse_file(path, path.relative_to(ROOT).as_posix(), sections, issues)
    if not sections and not issues:
        issues.append(f"{KNOWLEDGE}: no sections found")
    return sections, issues


def dependency_issues(sections):
    issues = []
    active = []
    state = {}

    def visit(identifier):
        section = sections[identifier]
        state[identifier] = "visiting"
        active.append(identifier)
        for dependency in section.dependencies:
            if dependency not in sections:
                issues.append(f"{section.source}:{section.dependency_line}: unresolved dependency {dependency} in {identifier}")
            elif state.get(dependency) == "visiting":
                cycle = active[active.index(dependency):] + [dependency]
                issues.append(f"{section.source}:{section.dependency_line}: circular dependency {' -> '.join(cycle)}")
            elif dependency not in state:
                visit(dependency)
        active.pop()
        state[identifier] = "done"

    for identifier in sorted(sections):
        if identifier not in state:
            visit(identifier)
    return issues


def select_sections(sections, identifiers, include_dependencies):
    selected = []
    seen = set()
    pending = [(identifier, None) for identifier in reversed(identifiers)]
    while pending:
        identifier, parent = pending.pop()
        if identifier in seen:
            continue
        if identifier not in sections:
            if parent is not None:
                raise ValueError(f"{parent.source}:{parent.dependency_line}: unresolved dependency {identifier} in {parent.identifier}")
            raise ValueError(f"unknown section identifier: {identifier}")
        section = sections[identifier]
        seen.add(identifier)
        selected.append(section)
        if include_dependencies:
            pending.extend((dependency, section) for dependency in reversed(section.dependencies))
    return selected


def print_discovery(sections):
    for section in sections:
        print(f"{section.identifier}\t{section.title}\t{section.source}")


def report_issues(issues):
    for issue in issues:
        print(f"Error: {issue}", file=sys.stderr)
    return 1


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Discover and retrieve selected project knowledge sections.",
        epilog='Examples: context.py search "budget"; context.py get CORE.FINANCE FEATURE.BUDGETS.LOGIC; context.py get FEATURE.BUDGETS.LOGIC --deps',
    )
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("list", help="list identifiers, titles and source files")
    search = commands.add_parser("search", help="search identifiers, titles and keywords")
    search.add_argument("query")
    get = commands.add_parser("get", help="retrieve one or more exact section identifiers")
    get.add_argument("identifiers", nargs="+")
    get.add_argument("--deps", action="store_true", help="include recursively declared dependencies")
    commands.add_parser("validate", help="check markers, unique identifiers and dependencies")
    args = parser.parse_args(argv)

    sections, issues = load_sections()
    if args.command == "validate":
        issues.extend(dependency_issues(sections))
        if issues:
            return report_issues(issues)
        print(f"Knowledge base valid ({len(sections)} sections).")
        return 0
    if issues:
        return report_issues(issues)

    ordered = [sections[identifier] for identifier in sorted(sections)]
    if args.command == "list":
        print_discovery(ordered)
    elif args.command == "search":
        query = args.query.casefold()
        print_discovery(section for section in ordered if any(
            query in value.casefold() for value in (section.identifier, section.title, *section.keywords)
        ))
    else:
        try:
            selected = select_sections(sections, args.identifiers, args.deps)
        except ValueError as error:
            return report_issues([str(error)])
        for index, section in enumerate(selected):
            if index:
                print()
            print(f"[{section.identifier}] {section.location}\n{section.content}")
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    sys.exit(main())
