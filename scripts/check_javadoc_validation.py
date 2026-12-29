"""Reject wrong versions, generic destinations, wrong methods and corrupt jars."""
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo
import hashlib
import stat
import unittest
from check_javadoc import check_target
from install_javadoc import safe_members, verified_archive
from check_external_links import redirected_elsewhere


class JavadocValidationChecks(unittest.TestCase):
    html = ('<title>Example (fluxtion-runtime 1.2.0 API)</title>'
            '<meta name="description" content="declaration: package: sample, class: Example">'
            '<section id="onEvent(java.lang.Object)">onEvent</section>')

    def check(self, html=None, fragment='onEvent(java.lang.Object)', label='onEvent'):
        return check_target(html or self.html, 'sample/Example.html', fragment,
                            label, 'fluxtion-runtime', '1.2.0')

    def test_named_class_and_method_pass(self):
        self.check()
        self.check(fragment='', label='Example')

    def test_old_version_or_version_list_is_rejected(self):
        for html in (self.html.replace('1.2.0', '1.0.9'), '<html>Available versions: 1.2.0</html>'):
            with self.subTest(html=html), self.assertRaises(ValueError):
                self.check(html=html)

    def test_existing_but_wrong_class_or_method_is_rejected(self):
        for fragment, label in [('', 'DifferentClass'), ('onEvent(java.lang.Object)', 'bufferEvent'),
                                ('onEvent(java.lang.Object)', 'DifferentClass.onEvent'),
                                ('missing()', 'missing')]:
            with self.subTest(label=label), self.assertRaises(ValueError):
                self.check(fragment=fragment, label=label)

    def test_corrupt_download_is_rejected(self):
        with TemporaryDirectory(dir=Path(__file__).resolve().parents[1] / 'build-reports') as temp:
            path = Path(temp) / 'sample.jar'
            path.write_bytes(b'changed artifact')
            with self.assertRaises(ValueError):
                verified_archive(path, hashlib.sha256(b'approved artifact').hexdigest())

    def test_extraction_rejects_parent_paths_and_symlinks(self):
        with TemporaryDirectory(dir=Path(__file__).resolve().parents[1] / 'build-reports') as temp:
            for name in ('../outside', '/absolute', 'link'):
                path = Path(temp) / 'sample.jar'
                with ZipFile(path, 'w') as archive:
                    info = ZipInfo(name)
                    if name == 'link':
                        info.external_attr = (stat.S_IFLNK | 0o777) << 16
                    archive.writestr(info, 'target')
                with ZipFile(path) as archive, self.assertRaises(ValueError):
                    safe_members(archive)

    def test_changed_destination_is_visible(self):
        self.assertTrue(redirected_elsewhere('https://javadoc.io/doc/example/1.2.0/',
                                            'https://javadoc.io/versions/example'))
        self.assertTrue(redirected_elsewhere('https://example.org/version/1.2.0/',
                                            'https://example.org/version/1.0.9/'))
        self.assertFalse(redirected_elsewhere('http://example.org/page', 'https://example.org/page/'))


if __name__ == '__main__':
    unittest.main(verbosity=2)
