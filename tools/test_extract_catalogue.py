import collections
import copy
import json
import pathlib
import unittest

from PIL import Image

from tools import extract_catalogue
from tools.extract_catalogue import validate_catalogue


ASSETS = pathlib.Path("app/src/main/assets")


class CatalogueTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data = json.loads((ASSETS / "catalogue.json").read_text(encoding="utf-8"))

    def test_complete_real_catalogue(self):
        validate_catalogue(self.data, ASSETS)
        questions = self.data["questions"]
        self.assertEqual(list(range(1, 301)), sorted(q["id"] for q in questions))
        self.assertEqual(
            {"BASIS": 72, "BINNEN": 181, "SEGELN": 47},
            dict(collections.Counter(q["section"] for q in questions)),
        )
        for question in questions:
            self.assertEqual({"a", "b", "c", "d"}, {a["id"] for a in question["answers"]})
            self.assertEqual(4, len(question["answers"]))
            self.assertEqual("a", question["correctAnswerId"])

    def test_missing_and_duplicate_questions_are_rejected(self):
        for mutate in ("missing", "duplicate"):
            with self.subTest(mutate=mutate):
                data = copy.deepcopy(self.data)
                if mutate == "missing":
                    data["questions"].pop()
                else:
                    data["questions"][-1] = data["questions"][0]
                with self.assertRaises(ValueError):
                    validate_catalogue(data, ASSETS)

    def test_missing_image_is_rejected(self):
        data = copy.deepcopy(self.data)
        data["questions"][0]["images"].append("catalogue_images/not_present.png")
        with self.assertRaises(ValueError):
            validate_catalogue(data, ASSETS)

    def test_missing_answer_is_rejected(self):
        data = copy.deepcopy(self.data)
        data["questions"][0]["answers"].pop()
        with self.assertRaises(ValueError):
            validate_catalogue(data, ASSETS)

    def test_replacements_preserve_inline_and_answer_positions(self):
        replace = getattr(extract_catalogue, "apply_image_replacements", None)
        self.assertIsNotNone(replace)
        questions = [{
            "text": "Signal ([[image:catalogue_images/old.png]])",
            "images": ["catalogue_images/unchanged.png"],
            "answers": [{"text": "Answer", "images": ["catalogue_images/answer.png"]}],
        }]
        replace(questions, {
            "catalogue_images/old.png": "catalogue_images/new.png",
            "catalogue_images/answer.png": "catalogue_images/new_answer.png",
        })
        self.assertEqual("Signal ([[image:catalogue_images/new.png]])", questions[0]["text"])
        self.assertEqual(["catalogue_images/unchanged.png"], questions[0]["images"])
        self.assertEqual(["catalogue_images/new_answer.png"], questions[0]["answers"][0]["images"])

    def test_replacements_reject_unmatched_source(self):
        replace = getattr(extract_catalogue, "apply_image_replacements", None)
        self.assertIsNotNone(replace)
        with self.assertRaisesRegex(ValueError, "not found"):
            replace([{"text": "Question", "images": [], "answers": []}], {
                "catalogue_images/missing.png": "catalogue_images/new.png",
            })

    def test_official_images_preserve_catalogue_positions(self):
        annotations = json.loads(pathlib.Path("tools/catalogue_images.json").read_text())
        replacements = json.loads(pathlib.Path("tools/catalogue_elwis_images.json").read_text())
        by_original = {entry["pdf_asset"]: entry for entry in replacements}
        self.assertEqual(len(replacements), len(by_original))
        questions = {question["id"]: question for question in self.data["questions"]}
        expected = collections.defaultdict(list)
        for annotation in annotations:
            entry = by_original[annotation["asset"]]
            self.assertEqual(annotation["question"], entry["question"])
            expected[(annotation["question"], annotation["answer"])].append(entry["asset"])
            with Image.open(ASSETS / entry["asset"]) as image:
                self.assertEqual(tuple(entry["source_size"]), image.size)
                image.verify()

        self.assertEqual(len(annotations), len(replacements))
        for (number, answer_id), images in expected.items():
            question = questions[number]
            content = question if answer_id is None else next(
                answer for answer in question["answers"] if answer["id"] == answer_id
            )
            actual = content["images"] + extract_catalogue.TOKEN.findall(content["text"])
            self.assertEqual(images, actual, f"Question {number}, answer {answer_id}")
