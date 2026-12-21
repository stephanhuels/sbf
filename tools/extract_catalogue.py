#!/usr/bin/env python3
"""Extract the user-supplied SBF question catalogue and its illustrations."""

import json
import math
import re
from pathlib import Path

import Quartz
from PIL import Image
from pypdf import PdfReader


ROOT = Path(__file__).resolve().parents[1]
PDF = Path("/Users/Q293920/Documents/Fragenkatalog-Binnen-August-2023.pdf")
ASSETS = ROOT / "app/src/main/assets"
IMAGE_DIR = ASSETS / "catalogue_images"
TOKEN = re.compile(r"\[\[image:(catalogue_images/[a-zA-Z0-9_.-]+\.png)\]\]")
MARKER = re.compile(r"^\s*(\d{1,3}|[a-d])\.\s+(.*)$")


def section_for(number):
    if 1 <= number <= 72:
        return "BASIS"
    if 73 <= number <= 253:
        return "BINNEN"
    if 254 <= number <= 300:
        return "SEGELN"
    raise ValueError(f"Invalid question number {number}")


def validate_catalogue(data, assets):
    if data.get("version") != 1 or not data.get("source"):
        raise ValueError("Invalid catalogue metadata")
    questions = data.get("questions")
    if not isinstance(questions, list):
        raise ValueError("Missing questions")
    ids = [question.get("id") for question in questions]
    if sorted(ids) != list(range(1, 301)):
        raise ValueError("Questions must contain every ID 1–300 exactly once")

    def validate_content(content):
        text = content.get("text")
        images = content.get("images")
        if not isinstance(text, str) or not text.strip() or not isinstance(images, list):
            raise ValueError("Missing question or answer content")
        tokens = TOKEN.findall(text)
        if "[[image:" in TOKEN.sub("", text):
            raise ValueError(f"Malformed image token in {text!r}")
        for path in images + tokens:
            if not isinstance(path, str) or not re.fullmatch(
                r"catalogue_images/[a-zA-Z0-9_.-]+\.png", path
            ):
                raise ValueError(f"Invalid image path: {path!r}")
            if not (assets / path).is_file():
                raise ValueError(f"Missing image: {path}")

    for question in questions:
        number = question["id"]
        if question.get("section") != section_for(number):
            raise ValueError(f"Wrong section for question {number}")
        validate_content(question)
        answers = question.get("answers")
        if not isinstance(answers, list) or len(answers) != 4:
            raise ValueError(f"Question {number} does not have four answers")
        if {answer.get("id") for answer in answers} != set("abcd"):
            raise ValueError(f"Question {number} has invalid answer IDs")
        if question.get("correctAnswerId") != "a":
            raise ValueError(f"Question {number} has an incorrect answer key")
        for answer in answers:
            validate_content(answer)


def extract_text(reader):
    questions = []
    current = None
    content = None
    for page_number, page in enumerate(reader.pages[1:], 2):
        text = page.extract_text()
        if not text:
            raise ValueError(f"Page {page_number} has no extractable text")
        active = page_number not in (2, 22, 74)
        for raw in text.splitlines():
            line = raw.strip()
            if not line:
                continue
            if not active:
                start = {2: "1.", 22: "73.", 74: "254."}[page_number]
                if not line.startswith(start):
                    continue
                active = True
            if line.startswith(("Sie sind hier:", "Stand:", "©", "ELWIS -")):
                break
            if re.match(r"^\d+ von \d+\s+\d{2}\.\d{2}\.\d{4}", line):
                break
            match = MARKER.match(line)
            if match:
                marker, line = match.groups()
                if marker.isdigit():
                    number = int(marker)
                    current = {
                        "id": number,
                        "section": section_for(number),
                        "text": "",
                        "images": [],
                        "answers": [],
                        "correctAnswerId": "a",
                    }
                    questions.append(current)
                    content = current
                else:
                    if current is None:
                        raise ValueError(f"Answer before question on page {page_number}")
                    content = {"id": marker, "text": "", "images": []}
                    current["answers"].append(content)
            if content is None:
                raise ValueError(f"Unattached text on page {page_number}: {line}")
            content["text"] = (content["text"] + " " + line).strip()
    return questions


def apply_image_replacements(questions, replacements):
    remaining = set(replacements)

    def replace_path(path):
        if path in replacements:
            remaining.discard(path)
            return replacements[path]
        return path

    for question in questions:
        for content in [question, *question["answers"]]:
            content["images"] = [replace_path(path) for path in content["images"]]
            content["text"] = TOKEN.sub(
                lambda match: f"[[image:{replace_path(match.group(1))}]]", content["text"]
            )
    if remaining:
        raise ValueError(f"Image replacement sources not found: {sorted(remaining)}")


def render_page(document, page_number, scale):
    page = Quartz.CGPDFDocumentGetPage(document, page_number)
    bounds = Quartz.CGPDFPageGetBoxRect(page, Quartz.kCGPDFMediaBox)
    width = math.ceil(bounds.size.width * scale)
    height = math.ceil(bounds.size.height * scale)
    context = Quartz.CGBitmapContextCreate(
        None, width, height, 8, width * 4, Quartz.CGColorSpaceCreateDeviceRGB(),
        Quartz.kCGImageAlphaPremultipliedLast | Quartz.kCGBitmapByteOrder32Big,
    )
    if context is None:
        raise ValueError(f"Unable to render PDF page {page_number}")
    Quartz.CGContextSetRGBFillColor(context, 1, 1, 1, 1)
    Quartz.CGContextFillRect(context, Quartz.CGRectMake(0, 0, width, height))
    Quartz.CGContextScaleCTM(context, scale, scale)
    Quartz.CGContextDrawPDFPage(context, page)
    image = Quartz.CGBitmapContextCreateImage(context)
    pixels = Quartz.CGDataProviderCopyData(Quartz.CGImageGetDataProvider(image))
    return Image.frombytes("RGBA", (width, height), bytes(pixels)).convert("RGB"), bounds


def extract_images(reader, questions):
    encoded_path = str(PDF).encode()
    url = Quartz.CFURLCreateFromFileSystemRepresentation(
        None, encoded_path, len(encoded_path), False
    )
    document = Quartz.CGPDFDocumentCreateWithURL(url)
    if document is None:
        raise ValueError(f"Unable to open {PDF}")
    by_id = {question["id"]: question for question in questions}
    annotations = []
    current_id = None
    answer_id = None
    IMAGE_DIR.mkdir(parents=True, exist_ok=True)
    for page_number, page in enumerate(reader.pages[1:], 2):
        events = []

        def on_text(text, cm, tm, font, size):
            for line in text.splitlines():
                match = MARKER.match(line)
                if match:
                    events.append((float(tm[5]), "marker", match.group(1)))

        def on_operand(operation, arguments, cm, tm):
            if operation != b"Do":
                return
            a, b, c, d, x, y = map(float, cm)
            if abs(b) > 0.01 or abs(c) > 0.01 or a <= 0 or d <= 0:
                raise ValueError(f"Unsupported image transform on page {page_number}: {cm}")
            if page_number in (2, 22, 74) and x > 300 and y > 700:
                return
            events.append((y + d / 2, "image", (x, y, a, d)))

        page.extract_text(visitor_text=on_text, visitor_operand_before=on_operand)
        rendered = None
        image_number = 0
        for _, kind, value in sorted(events, key=lambda event: event[0], reverse=True):
            if kind == "marker":
                if value.isdigit():
                    current_id = int(value)
                    answer_id = None
                else:
                    answer_id = value
                continue
            if current_id not in by_id:
                raise ValueError(f"Unattached image on page {page_number}")
            if rendered is None:
                rendered, bounds = render_page(document, page_number, 2)
            image_number += 1
            x, y, width, height = value
            rectangle = (
                max(0, math.floor(x * 2)),
                max(0, math.floor((bounds.size.height - y - height) * 2)),
                min(rendered.width, math.ceil((x + width) * 2)),
                min(rendered.height, math.ceil((bounds.size.height - y) * 2)),
            )
            filename = f"q{current_id:03d}_p{page_number:02d}_{image_number}.png"
            rendered.crop(rectangle).save(IMAGE_DIR / filename, optimize=True)
            path = f"catalogue_images/{filename}"
            question = by_id[current_id]
            if answer_id is None:
                if current_id in (4, 5):
                    question["text"], replacements = re.subn(
                        r"\(\s*\)", f"([[image:{path}]])", question["text"], count=1
                    )
                    if replacements != 1:
                        raise ValueError(f"Missing inline symbol position in question {current_id}")
                else:
                    question["images"].append(path)
            else:
                matches = [answer for answer in question["answers"] if answer["id"] == answer_id]
                if len(matches) != 1:
                    raise ValueError(f"Unattached image in question {current_id} answer {answer_id}")
                matches[0]["images"].append(path)
            annotations.append({
                "page": page_number, "question": current_id, "answer": answer_id,
                "rect": [round(v, 2) for v in value], "asset": path,
            })
    return annotations


def main():
    reader = PdfReader(str(PDF))
    if len(reader.pages) != 85:
        raise ValueError(f"Unexpected catalogue length: {len(reader.pages)} pages")
    questions = extract_text(reader)
    annotations = extract_images(reader, questions)
    replacement_entries = json.loads(
        (ROOT / "tools/catalogue_elwis_images.json").read_text(encoding="utf-8")
    )
    replacements = {entry["pdf_asset"]: entry["asset"] for entry in replacement_entries}
    if len(replacements) != len(replacement_entries):
        raise ValueError("Duplicate image replacement source")
    apply_image_replacements(questions, replacements)
    data = {
        "version": 1,
        "source": "Fragenkatalog Binnen, Stand 01. August 2023, © Wasserstraßen- und Schifffahrtsverwaltung des Bundes",
        "questions": questions,
    }
    validate_catalogue(data, ASSETS)
    (ASSETS / "catalogue.json").write_text(
        json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    (ROOT / "tools/catalogue_images.json").write_text(
        json.dumps(annotations, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"Extracted {len(questions)} questions and {len(annotations)} illustrations")


if __name__ == "__main__":
    main()
