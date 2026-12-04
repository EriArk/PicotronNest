import os
import shutil
from pathlib import Path
import subprocess
import tempfile
import unittest


class GameLibraryHost(unittest.TestCase):
    def test_native_library_contract(self):
        here = Path(__file__).resolve().parent
        suffix = '.exe' if os.name == 'nt' else ''
        jdk_home = os.environ.get('JAVA_HOME')
        if not jdk_home and os.name == 'nt':
            jdk_home = r'C:\Program Files\Android\Android Studio\jbr'
        java = str(Path(jdk_home) / 'bin' / ('java' + suffix)) if jdk_home else shutil.which('java')
        javac = str(Path(jdk_home) / 'bin' / ('javac' + suffix)) if jdk_home else shutil.which('javac')
        if not java or not javac:
            self.fail('A JDK is required; set JAVA_HOME or add java and javac to PATH')
        with tempfile.TemporaryDirectory() as temp:
            sources = [here / 'src/art/picotronnest/executionlab' / n for n in
                       ('GameLibrary.java', 'FrontendCart.java', 'ProjectFiles.java', 'RuntimeStore.java', 'RuntimeZip.java', 'RuntimeCompatibility.java')]
            subprocess.run([javac, '--release', '8', '-encoding', 'UTF-8', '-Xlint:all,-options', '-Werror',
                            '-d', temp, *map(str, sources), str(here / 'tests/GameLibraryChecks.java'),
                            str(here / 'tests/FrontendCartChecks.java')], check=True, timeout=30)
            subprocess.run([java, '-cp', temp, 'art.picotronnest.executionlab.GameLibraryChecks',
                            str(Path(temp) / 'library')], check=True, timeout=30)
            subprocess.run([java, '-cp', temp, 'art.picotronnest.executionlab.FrontendCartChecks',
                            str(Path(temp) / 'frontend')], check=True, timeout=30)
