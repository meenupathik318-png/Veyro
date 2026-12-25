"""Packs the public speech-embedding network (Google, Apache 2.0, via openWakeWord) and the trained classifier into wake.bin."""
import struct, sys, numpy as np, onnx
from onnx import numpy_helper as nh
def pack(models, head, path, vad=None):
    mel, emb = onnx.load(models + '/melspectrogram.onnx').graph, onnx.load(models + '/embedding_model.onnx').graph
    M, E = ({t.name: nh.to_array(t) for t in g.initializer} for g in (mel, emb))
    out = [b"VEY2", struct.pack("<i", len(head['b1']))]
    def put(a):
        a = np.asarray(a, np.float32).ravel(); s = float(np.abs(a).max()) / 32767 or 1.0
        out.append(struct.pack("<f", s) + np.round(a / s).astype('<i2').tobytes())
    conv = [v for v in M.values() if v.shape == (257, 1, 512)]
    real = [c for c in conv if abs(c[0]).max() > 1e-3][0]
    put(real[0, 0]); put([v for v in M.values() if v.shape == (257, 32)][0])
    for n in emb.node:
        if n.op_type != 'Conv': continue
        w = E[n.input[1]]; b = E[n.input[2]] if len(n.input) > 2 else np.zeros(w.shape[0], np.float32)
        put(w.transpose(2, 3, 1, 0)); put(b)
    put(head['mean']); put(head['scale']); put(head['w1']); put(head['b1']); put(head['w2']); put([head['b2']])
    put(vad['w'] if vad is not None else np.zeros(192)); put([vad['b'] if vad is not None else 0.])
    open(path, 'wb').write(b"".join(out))
if __name__ == '__main__':
    # export.py <folder with the two onnx files> head.npz vad.npz wake.bin
    pack(sys.argv[1], dict(np.load(sys.argv[2])), sys.argv[4], dict(np.load(sys.argv[3])))
