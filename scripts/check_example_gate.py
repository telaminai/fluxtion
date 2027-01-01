"""Functional checks for inclusion failures. No Java execution or repository mutation."""
from copy import deepcopy
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch
import hashlib, json, shutil, tempfile, unittest
import example_content as gate

class GateChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config,cls.receipt,cls.source=gate.load()

    def test_recorded_output_and_catalogue(self):
        rendered=gate.worked(self.config,self.receipt,self.source)
        output=rendered['<!-- example:groupby-output -->'].split('```text\n')[1].split('```')[0].splitlines()
        self.assertEqual(9,len(output))
        self.assertEqual('ODD/EVEN map:{evens=1}',output[-1])
        table=gate.catalogue(self.config,self.source)
        self.assertEqual(76,table.count('<br>Check:'))
        self.assertNotIn('/blob/main/',table)
        self.assertEqual(1,sum(value.count('## Run it yourself') for value in rendered.values()))
        visible=rendered['<!-- example:groupby-source -->'].split('```java\n')[1].split('```')[0]
        self.assertTrue(10<=len(visible.splitlines())<=20)
        self.assertNotIn('import ',visible)
        self.assertNotIn('SPDX',visible)
        self.assertIn('??? info',rendered['<!-- example:groupby-source -->'])

    def test_receipt_failures(self):
        for key,value in [('runtime','0.0.0'),('source_commit','wrong'),('failures',1),('errors',1),('skipped',1),('tests',0),('methods',{})]:
            with self.subTest(key=key):
                receipt=deepcopy(self.receipt);receipt[key]=value
                with self.assertRaises(ValueError):gate.validate(self.config,receipt,self.source)

    def test_file_failures(self):
        scratch=gate.ROOT/'scratch';scratch.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=scratch) as d:
            root=Path(d);(root/'A.java').write_text('original')
            hashes={'A.java':hashlib.sha256(b'original').hexdigest()}
            self.assertEqual('original',gate.checked_file(root,'A.java',hashes))
            for name,checks in [('missing.java',hashes),('A.java',{}),('../escape.java',hashes)]:
                with self.subTest(name=name),self.assertRaises(ValueError):gate.checked_file(root,name,checks)
            (root/'A.java').write_text('changed')
            with self.assertRaises(ValueError):gate.checked_file(root,'A.java',hashes)

    def test_regions(self):
        valid='// docs:start sample\n  x();\n// docs:end sample\n'
        self.assertEqual('  x();',gate.region(valid,'sample'))
        invalid=['',valid+valid,'// docs:end sample\nx();\n// docs:start sample',
                 '// docs:start sample\n\n// docs:end sample',
                 '// docs:start sample\n// docs:start nested\nx();\n// docs:end sample']
        for source in invalid:
            with self.subTest(source=source),self.assertRaises(ValueError):gate.region(source,'sample')

    def test_output_must_be_whole_assertion(self):
        good='@Test void check() {\n        assertEquals(List.of("one", "two"), run("Sample"));\n    }'
        self.assertEqual('one\ntwo',gate.expected_lines(good,'check','Sample'))
        for bad in [good.replace('assertEquals','assertTrue'),good.replace('"one"','computed()'),
                    good.replace('assertEquals','// assertEquals'),good.replace('run("Sample")','run("Sample").subList(0, 2)'),
                    good.replace('assertEquals','if (false) assertEquals'),good+good]:
            with self.subTest(source=bad),self.assertRaises(ValueError):gate.expected_lines(bad,'check','Sample')

    def test_release_gate(self):
        config=deepcopy(self.config);config['release_commit']=config['snapshot_commit']
        with patch.object(gate.subprocess,'run',return_value=SimpleNamespace(returncode=1,stdout='',stderr='')):
            with self.assertRaisesRegex(ValueError,'Missing examples tag'):gate.validate_release(config,Path('fixture'),self.receipt,self.source)
        with patch.object(gate.subprocess,'run',return_value=SimpleNamespace(returncode=0,stdout='different\n')):
            with self.assertRaisesRegex(ValueError,'approved immutable commit'):gate.validate_release(config,Path('fixture'),self.receipt,self.source)
        def git_result(args,**kwargs):
            if 'rev-parse' in args:return SimpleNamespace(returncode=0,stdout=config['snapshot_commit']+'\n')
            return SimpleNamespace(returncode=0,stdout=(self.source/args[-1].split(':',1)[1]).read_bytes())
        with patch.object(gate.subprocess,'run',side_effect=git_result):
            gate.validate_release(config,Path('fixture'),self.receipt,self.source)
            missing=deepcopy(config);missing['worked_example']['source_region']='absent'
            with self.assertRaisesRegex(ValueError,'snippet marks'):gate.validate_release(missing,Path('fixture'),self.receipt,self.source)
        def changed_result(args,**kwargs):
            return git_result(args,**kwargs) if 'rev-parse' in args else SimpleNamespace(returncode=0,stdout=b'changed')
        with patch.object(gate.subprocess,'run',side_effect=changed_result):
            with self.assertRaisesRegex(ValueError,'Tag content differs'):gate.validate_release(config,Path('fixture'),self.receipt,self.source)

    def test_release_marked_inclusion(self):
        scratch=gate.ROOT/'scratch';scratch.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=scratch) as d:
            source=Path(d);config=deepcopy(self.config);receipt=deepcopy(self.receipt)
            config['mode']='release';config['release_commit']=config['snapshot_commit']
            for name in receipt['files']:
                dest=source/name;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(self.source/name,dest)
            example=config['worked_example']
            example['output_region']='fixture-output'
            for key,region_key in [('source','source_region'),('test','output_region')]:
                file=source/example[key];original=file.read_text()
                if key=='test':file.write_text('// docs:start '+example[region_key]+'\n'+original+'\n// docs:end '+example[region_key]+'\n')
                receipt['files'][example[key]]=hashlib.sha256(file.read_bytes()).hexdigest()
            def tagged(args,**kwargs):
                if 'rev-parse' in args:return SimpleNamespace(returncode=0,stdout=config['snapshot_commit']+'\n')
                return SimpleNamespace(returncode=0,stdout=(source/args[-1].split(':',1)[1]).read_bytes())
            with patch.object(gate.subprocess,'run',side_effect=tagged):gate.validate_release(config,Path('fixture'),receipt,source)
            rendered=gate.worked(config,receipt,source)
            self.assertIn('/blob/v1.2.0/',rendered['<!-- example:groupby-source -->'])
            self.assertNotIn('docs:start',rendered['<!-- example:groupby-output -->'])

class SnippetChecks(unittest.TestCase):
    def setUp(self):
        self.config,self.receipt,self.source=gate.load()
        import checked_snippets
        self.snippets=checked_snippets
        self.helpers=(gate.checked_file,gate.region,gate.footer,gate.require)
    def test_exact_parameterised_output(self):
        result=self.snippets.render('<!-- checked-output:lifecycle -->',self.config,self.receipt,self.source,self.helpers)
        self.assertIn('Initialise\nStart\nStop\nTearDown',result)
        self.assertIn('/blob/v1.2.0/',result)
    def test_failed_suite_cannot_supply_output(self):
        receipt=deepcopy(self.receipt)
        for key in receipt['extra_suites']:
            if key.endswith('AnnotatedNodeExamplesTest.java'):receipt['extra_suites'][key]['errors']=1
        with self.assertRaisesRegex(ValueError,'No passing suite'):
            self.snippets.render('<!-- checked-output:lifecycle -->',self.config,receipt,self.source,self.helpers)
    def test_changed_assertion_is_refused(self):
        def changed(root,name,hashes):
            result=gate.checked_file(root,name,hashes)
            return result.replace('assertEquals(List.of(expected.split', 'assertNotEquals(List.of(expected.split') if name.endswith('AnnotatedNodeExamplesTest.java') else result
        with self.assertRaisesRegex(ValueError,'Changed output assertion'):
            self.snippets.render('<!-- checked-output:lifecycle -->',self.config,self.receipt,self.source,(changed,*self.helpers[1:]))

class HostedBoundaryChecks(unittest.TestCase):
    def render(self, markdown):
        import example_hook
        page=SimpleNamespace(file=SimpleNamespace(src_uri='build/groups.md'))
        return example_hook.on_page_markdown(markdown,page=page)

    def test_explanation_follows_real_call_instead_of_page_intro(self):
        intro='# Graphs\n\n<p class="lead">Choose an operation.</p>\n\n'
        block='```java\nvar processor = DataFlowBuilder.build(graph);\n```'
        rendered=self.render(intro+block+'\n\n'+block)
        self.assertTrue(rendered.startswith(intro+block))
        self.assertEqual(1,rendered.count('This graph-construction call uses the hosted compiler'))
        self.assertIn('[sign in before running it](sign-in.md)',rendered)

    def test_prose_and_unrelated_builders_do_not_trigger_note(self):
        prose='The DataFlowBuilder.build() entry is in the catalogue.\n\n```java\nvar result = OtherBuilder.build();\n```'
        self.assertEqual(prose,self.render(prose))
        interpreted='```java\nrun(FluxtionInterpreter.interpret(Graph::build));\n```'
        self.assertIn('uses the hosted compiler',self.render(interpreted))

    def test_complete_source_stays_inside_expandable_details(self):
        import markdown
        source='??? info "Complete timer node"\n\n    <!-- public-code:timer-notice -->\n\nAfter the source.\n'
        rendered=markdown.markdown(self.render(source),extensions=['pymdownx.details','pymdownx.superfences'])
        self.assertIn('<details',rendered)
        inside,after=rendered.split('</details>',1)
        self.assertIn('OneShotNotice',inside)
        self.assertIn('ScheduledTriggerNode',inside)
        self.assertIn('After the source.',after)
        self.assertNotIn('public-code:',rendered)

if __name__=='__main__':unittest.main(verbosity=2)
