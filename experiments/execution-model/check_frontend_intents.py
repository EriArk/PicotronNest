"""Check the candidate and owned caller on an explicitly selected, unconfigured emulator."""
import argparse
import subprocess
import time
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--adb', default='adb')
    args = parser.parse_args()
    if not args.serial.startswith('emulator-'):
        parser.error('use a disposable emulator with a fresh candidate and screenshot-tests.apk')

    def shell(*command):
        return subprocess.check_output([args.adb, '-s', args.serial, 'shell', *command],
                                       text=True, timeout=25)

    def resumed():
        return next((line for line in shell('dumpsys', 'activity', 'activities').splitlines()
                     if 'mResumedActivity:' in line or 'topResumedActivity=' in line), '')

    def wait_for(activity):
        end = time.monotonic() + 25
        while time.monotonic() < end:
            if activity in resumed():
                return
            time.sleep(0.25)
        raise AssertionError(f'Expected {activity}; resumed {resumed()}')

    def visible(text):
        xml = '/data/local/tmp/picotronnest-frontend-window.xml'
        shell('uiautomator', 'dump', xml)
        nodes = ET.fromstring(shell('cat', xml))
        if not any(text in node.get('text', '') for node in nodes.iter()):
            raise AssertionError(f'Missing UI text: {text}')

    caller = 'art.picotronnest.screenshottest/art.picotronnest.executionlab.FrontendTestCaller'
    for mode, error in [('no-grant', 'readable Android content URI'),
                        ('unreadable', 'Could not open cartridge'), ('owned', None), ('owned', None)]:
        shell('am', 'start', '-W', '-n', caller, '--es', 'mode', mode)
        if error:
            wait_for('FrontendActivity')
            visible(error)
        else:
            wait_for('RuntimeSetupActivity')
            visible('Get started')
        shell('input', 'keyevent', 'KEYCODE_BACK')
        wait_for('FrontendTestCaller')
        # Finish our caller so the next run gets a fresh test action.
        shell('input', 'keyevent', 'KEYCODE_BACK')
        print(f'PASS {mode} and return to originating caller', flush=True)

    shell('am', 'start', '-W', '-n', caller, '--es', 'mode', 'owned')
    wait_for('RuntimeSetupActivity')
    shell('am', 'start', '-W', '-f', '0x18000000',  # NEW_TASK | MULTIPLE_TASK
          '-n', caller, '--es', 'mode', 'owned')
    wait_for('FrontendActivity')
    visible('Another cartridge request is open')
    shell('input', 'keyevent', 'KEYCODE_BACK')
    wait_for('FrontendTestCaller')
    shell('input', 'keyevent', 'KEYCODE_BACK')
    wait_for('RuntimeSetupActivity')
    shell('input', 'keyevent', 'KEYCODE_BACK')
    wait_for('FrontendTestCaller')
    shell('input', 'keyevent', 'KEYCODE_BACK')
    print('PASS duplicate request returns through its own task; original setup still open', flush=True)

    shell('am', 'start', '-W', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER',
          '-n', 'art.picotronnest/art.picotronnest.executionlab.LauncherActivity')
    wait_for('RuntimeSetupActivity')
    visible('Get started')
    shell('input', 'keyevent', 'KEYCODE_BACK')
    print('PASS ordinary app icon after external cancellation', flush=True)


if __name__ == '__main__':
    main()
