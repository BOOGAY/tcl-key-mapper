"""Offline build regressions using only temporary fixtures and stub tools."""

from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
from pathlib import Path
import sys
import tempfile
import threading
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build


class BuildTests(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.jar = self.root / 'android-json.jar'
        self.data = b'checked dependency'
        for mock in (patch.object(build, 'BUILD', self.root),
                     patch.object(build, 'JSON_SHA256', hashlib.sha256(self.data).hexdigest()),
                     patch.dict(build.os.environ, ANDROID_HOME=str(self.root))):
            mock.start()
            self.addCleanup(mock.stop)

    def work(self, name):
        path = self.root / name
        path.mkdir()
        return path

    def test_repair_interrupted_download_and_reuse_valid_cache(self):
        self.jar.write_bytes(b'partial')
        with patch.object(build, 'run'), patch.object(build.urllib.request, 'urlopen',
                return_value=io.BytesIO(self.data)) as fetch:
            build.tests(self.work('repair'))
            build.tests(self.work('reuse'))
            fetch.assert_called_once()
        self.assertEqual(self.jar.read_bytes(), self.data)

    def test_invalid_download_is_not_published_or_used(self):
        self.jar.write_bytes(b'previous')
        with patch.object(build, 'run') as run, patch.object(build.urllib.request, 'urlopen',
                return_value=io.BytesIO(b'bad download')) as fetch:
            with self.assertRaises(ValueError):
                build.tests(self.work('rejected'))
            fetch.assert_called_once()
            run.assert_not_called()
        self.assertEqual(self.jar.read_bytes(), b'previous')

    def test_parallel_first_builds_use_the_same_complete_local_key(self):
        ready = threading.Barrier(2, timeout=5)
        used = []

        def fake_tool(*args):
            if 'com.android.tools.r8.D8' in args:
                work = args[args.index('--output') + 1]
                (work / 'classes.dex').write_bytes(b'fixture')
            if '-genkeypair' in args:
                path = args[args.index('-keystore') + 1]
                ready.wait()
                with path.open('xb') as out:
                    out.write(path.parent.name.encode())
            if 'sign' in args:
                key = args[args.index('--ks') + 1]
                used.append(key.read_bytes())
                args[args.index('--out') + 1].write_bytes(b'fixture apk')

        with patch.object(build, 'run', side_effect=fake_tool), ThreadPoolExecutor(2) as pool:
            tasks = [pool.submit(build.apk, self.work(name), False) for name in ('first', 'second')]
            for task in tasks:
                task.result(timeout=10)
            build.apk(self.work('reuse'), False)
        published = (self.root / 'test.keystore').read_bytes()
        self.assertIn(published, (b'first', b'second'))
        self.assertEqual(used, [published] * 3)

    def test_aborted_key_generation_does_not_publish_partial_output(self):
        def fake_tool(*args):
            if 'com.android.tools.r8.D8' in args:
                work = args[args.index('--output') + 1]
                (work / 'classes.dex').write_bytes(b'fixture')
            if '-genkeypair' in args:
                args[args.index('-keystore') + 1].write_bytes(b'partial')
                raise OSError('interrupted')

        previous = self.root / 'tcl-key-mapper-test.apk'
        previous.write_bytes(b'last verified')
        with patch.object(build, 'run', side_effect=fake_tool), self.assertRaises(OSError):
            build.apk(self.work('failed'), False)
        self.assertFalse((self.root / 'test.keystore').exists())
        self.assertEqual(previous.read_bytes(), b'last verified')
