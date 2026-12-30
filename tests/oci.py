import io
from pathlib import Path
import runpy
import tarfile
import tempfile
import unittest

oci = runpy.run_path('app/src/main/assets/oci.py')


class Layers(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name) / 'root'
        self.root.mkdir()
        self.blob = self.root.parent / 'blob'

    def layer(self, *files):
        with tarfile.open(self.blob, 'w:gz') as out:
            for name, value in files:
                info = tarfile.TarInfo(name)
                if isinstance(value, str):
                    info.type, info.linkname = tarfile.SYMTYPE, value
                    out.addfile(info)
                else:
                    info.size = len(value)
                    out.addfile(info, io.BytesIO(value))
        oci['unpack'](self.blob, self.root, [128, 10])

    def test_whiteouts(self):
        self.layer(('a', b'old'), ('dir/b', b'old'))
        self.layer(('dir/c', b'new'), ('.wh.a', b''), ('dir/.wh..wh..opq', b''))
        self.assertFalse((self.root / 'a').exists())
        self.assertFalse((self.root / 'dir/b').exists())
        self.assertEqual((self.root / 'dir/c').read_bytes(), b'new')

    def test_reject(self):
        for path in ('../escape', '/absolute', '.wh...', '.wh..'):
            with self.assertRaises(ValueError):
                self.layer((path, b'bad'))
        with self.assertRaises(ValueError):
            self.layer(('link', '..'), ('link/escape', b'bad'))
        with self.assertRaises(ValueError):
            self.layer(('large', bytes(129)))
        with self.assertRaises(ValueError):
            oci['verify'](self.blob, 'sha256:wrong')


unittest.main()
