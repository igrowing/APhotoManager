"""Creates app/src/main/assets/recognition: the image half of TinyCLIP and one vector for each word.

pip install numpy onnx onnxruntime tokenizers
python make_recognition.py FOLDER
FOLDER has model_quantized.onnx and tokenizer.json of
https://huggingface.co/onnx-community/TinyCLIP-ViT-8M-16-Text-3M-YFCC15M-ONNX (MIT license)
"""
import os
import sys

import numpy as np
import onnxruntime
from onnx.utils import extract_model
from tokenizers import Tokenizer

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'app', 'src', 'main', 'assets', 'recognition')
PROMPT = 'a photo of a '
TEXT_LENGTH = 77
END_OF_TEXT = 49407


def read_words():
    with open(os.path.join(HERE, 'words.txt'), encoding='utf-8') as f:
        lines = [line.strip() for line in f if line.strip() and not line.startswith('#')]
    return [(line.split(':')[0].strip(), [x.strip() for x in line.split(':')[1].split(',')] if ':' in line else [])
            for line in lines]


def main(folder):
    model = os.path.join(folder, 'model_quantized.onnx')
    extract_model(model, os.path.join(OUT, 'tinyclip_image.onnx'), ['pixel_values'], ['image_embeds'],
                  check_model=False)
    session = onnxruntime.InferenceSession(model)
    tokenizer = Tokenizer.from_file(os.path.join(folder, 'tokenizer.json'))
    words = read_words()
    vectors = []
    for word, _ in words:
        ids = tokenizer.encode(PROMPT + word).ids[:TEXT_LENGTH]
        ids = ids[:ids.index(END_OF_TEXT) + 1]
        padding = TEXT_LENGTH - len(ids)
        vector = session.run(['text_embeds'], {
            'input_ids': np.array([ids + [END_OF_TEXT] * padding], np.int64),
            'attention_mask': np.array([[1] * len(ids) + [0] * padding], np.int64),
            'pixel_values': np.zeros((1, 3, 224, 224), np.float32)})[0][0]
        vectors.append(vector / np.linalg.norm(vector))
    np.array(vectors, '<f4').tofile(os.path.join(OUT, 'word_vectors.bin'))
    with open(os.path.join(OUT, 'words.tsv'), 'w', encoding='utf-8', newline='\n') as f:
        for word, general in words:
            f.write('\t'.join(x[0].upper() + x[1:] for x in [word] + general) + '\n')
    print(len(words), 'words')


if __name__ == '__main__':
    main(sys.argv[1])
