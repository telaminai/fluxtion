"""Exercise release decisions without network access."""
import unittest
from check_external_links import owned_address, problem_level


class LinkPolicyChecks(unittest.TestCase):
    def result(self, url, kind='link', status='failed'):
        return dict(url=url, kind=kind, status=status)

    def test_owned_links_remain_blocking(self):
        for url in ['https://telaminai.github.io/fluxtion/',
                    'https://fluxtion-playground.dev/',
                    'https://github.com/telaminai/fluxtion',
                    'https://codeload.github.com/telaminai/fluxtion-examples/zip/refs/tags/v1.2.0-docs.1',
                    'https://raw.githubusercontent.com/telaminai/fluxtion/main/docs/claude.txt',
                    'https://repo.repsy.io/mvn/fluxtion/fluxtion-public/']:
            with self.subTest(url=url):
                self.assertEqual('error', problem_level(self.result(url)))

    def test_artifact_failure_blocks_on_third_party_host(self):
        result = self.result('https://repo.maven.apache.org/maven2/com/telamin/fluxtion/plugin.pom', 'artifact')
        self.assertEqual('error', problem_level(result))

    def test_third_party_failure_warns(self):
        for url in ['https://javadoc.io/doc/com.telamin.fluxtion/',
                    'https://softwarepreservation.computerhistory.org/FORTRAN/paper/p25-backus.pdf',
                    'https://github.com/example/project']:
            with self.subTest(url=url):
                self.assertEqual('warning', problem_level(self.result(url)))

    def test_github_ownership_uses_the_exact_namespace(self):
        self.assertFalse(owned_address('https://github.com/telaminai-other/project'))
        self.assertFalse(owned_address('https://codeload.github.com/telaminai-other/project'))
        self.assertFalse(owned_address('https://example.org/telaminai/project'))

    def test_optional_strict_mode_and_refused_urls_block(self):
        self.assertEqual('error', problem_level(self.result('https://example.org/'), 'fail'))
        self.assertEqual('error', problem_level(self.result('http://localhost/', status='refused-non-public-url')))

    def test_success_has_no_warning_or_error(self):
        for url in ['https://telaminai.github.io/fluxtion/', 'https://example.org/']:
            self.assertIsNone(problem_level(self.result(url, status='passed')))


if __name__ == '__main__':
    unittest.main(verbosity=2)
