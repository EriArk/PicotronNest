import json
import re
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
NS='{http://schemas.android.com/apk/res/android}'


class CandidateContract(unittest.TestCase):
    def test_single_launcher_and_private_components(self):
        root=ET.parse(ROOT/'packaging/AndroidManifest.xml').getroot()
        app=root.find('application')
        self.assertEqual(app.get(NS+'debuggable'),'false')
        self.assertEqual(app.get(NS+'allowBackup'),'false')
        exported=[node for node in app if node.get(NS+'exported')=='true']
        self.assertEqual({node.get(NS+'name') for node in exported}, {
            'art.picotronnest.executionlab.LauncherActivity', 'art.picotronnest.executionlab.FrontendActivity'})
        frontend=next(node for node in exported if node.get(NS+'name').endswith('.FrontendActivity'))
        self.assertEqual(frontend.findall('intent-filter'),[])
        self.assertEqual(len(app.findall('.//intent-filter')),1)
        permissions={node.get(NS+'name') for node in root.findall('uses-permission')}
        self.assertEqual(permissions,{'android.permission.INTERNET','android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK'})
        self.assertEqual(root.find('uses-sdk').get(NS+'targetSdkVersion'),'36')

    def test_frontend_configs_target_the_exported_component(self):
        configs=ROOT/'docs/frontends'
        manifest=ET.parse(ROOT/'packaging/AndroidManifest.xml').getroot()
        activity=next(node for node in manifest.findall('application/activity')
                      if node.get(NS+'name').endswith('.FrontendActivity'))
        component=manifest.get('package')+'/'+activity.get(NS+'name')
        daijisho=json.loads((configs/'Picotron.json').read_text(encoding='utf-8'))
        player,=daijisho['playerList']
        self.assertFalse(player['killPackageProcesses'])
        pegasus=(configs/'metadata.pegasus.txt').read_text()
        for command in (player['amStartArguments'],pegasus):
            for part in (component,'android.intent.action.VIEW','{file.uri}','--grant-read-uri-permission'):
                self.assertIn(part,command)
        filters=[daijisho['platform']['acceptedFilenameRegex'],player['acceptedFilenameRegex'],
                 next(line[7:] for line in pegasus.splitlines() if line.startswith('regex: '))]
        for pattern in filters[:2]:
            self.assertTrue(pattern.startswith('^') and pattern.endswith('$'))
        for pattern in filters:
            for name in ('Game.P64','Луна (2).p64.PnG'):
                self.assertIsNotNone(re.search(pattern,name))
            for name in ('art.png','fake.p8.png','Game.p64.zip'):
                self.assertIsNone(re.search(pattern,name))
        rule=ET.parse(configs/'es_find_rules.xml').find('emulator')
        self.assertEqual(rule.findtext('rule/entry'),component)
        command=ET.parse(configs/'es_systems.xml').findtext('system/command')
        self.assertIn('%EMULATOR_'+rule.get('name')+'%',command)
        self.assertIn('%DATA%=%ROMPROVIDER%',command)

    def test_version_agreement(self):
        config=json.loads((ROOT/'packaging/candidate.json').read_text())
        root=ET.parse(ROOT/'packaging/AndroidManifest.xml').getroot()
        self.assertEqual(root.get('package'),config['application_id'])
        self.assertEqual(root.get(NS+'versionName'),config['version_name'])
        self.assertEqual(int(root.get(NS+'versionCode')),config['version_code'])


if __name__=='__main__':
    unittest.main()
