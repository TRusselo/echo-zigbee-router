#!/usr/bin/env python3
"""Build the Echo Plus (2nd gen) Zigbee router firmware with your own copy of
Silicon Labs' Gecko SDK. See README.md in this folder for the downloads.

    python3 firmware/build.py --sdk DIR --slc DIR --zap DIR --gcc DIR
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess

HERE = Path(__file__).resolve().parent
SDK_VERSION = '4.4.6'
CHIP = 'EFR32MG12P332F1024GL125'
# Silicon Labs' own files, under a license that does not allow sharing them.
# They are copied from your SDK and changed here instead.
SAMPLE = 'protocol/zigbee/app/framework/scenarios/z3/ZigbeeMinimal'


def name_attribute(name, code, value):
    return {'name': name, 'code': code, 'mfgCode': None, 'side': 'server',
            'type': 'char_string', 'included': 1, 'storageOption': 'RAM',
            'singleton': 1, 'bounded': 0, 'defaultValue': value, 'reportable': 0,
            'minInterval': 1, 'maxInterval': 65534, 'reportableChange': 0}


def router_settings(sample):
    """The SDK sample's Zigbee settings as a mains powered range extender that
    says it is a lidar-router."""
    settings = json.loads(sample)
    endpoint = settings['endpointTypes'][0]
    device = {'code': 8, 'profileId': 260, 'label': 'HA-rangeextender', 'name': 'HA-rangeextender'}
    endpoint.update(deviceTypeRef=device, deviceTypes=[device], deviceIdentifiers=[8],
                    deviceTypeName='HA-rangeextender', deviceTypeCode=8, deviceTypeProfileId=260)
    settings['endpoints'][0]['profileId'] = 260
    basic = next(c for c in endpoint['clusters'] if c['name'] == 'Basic' and c['side'] == 'server')
    attributes = basic['attributes']
    next(a for a in attributes if a['name'] == 'power source')['defaultValue'] = '0x01'
    attributes[1:1] = [name_attribute('manufacturer name', 4, 'DIY'),
                       name_attribute('model identifier', 5, 'lidar-router')]
    return json.dumps(settings, indent=2)


def run(command, log, **kwargs):
    with open(log, 'w') as out:
        code = subprocess.run([str(c) for c in command], stdout=out, stderr=subprocess.STDOUT, **kwargs).returncode
    if code:
        print('\n'.join(log.read_text(errors='replace').splitlines()[-30:]))
        raise SystemExit(f'{Path(command[0]).name} failed, see {log}')


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name, holds, text in (('sdk', 'gecko_sdk.slcs', f'Gecko SDK {SDK_VERSION}'),
                              ('slc', 'slc', 'the slc command line tool'),
                              ('zap', 'zap-cli', 'ZAP'),
                              ('gcc', 'bin/arm-none-eabi-gcc', 'Arm GNU Toolchain 12.2')):
        parser.add_argument('--' + name, type=Path, required=True, help=f'folder of {text}, the one with {holds}')
        parser.set_defaults(**{name + '_holds': holds})
    parser.add_argument('--out', type=Path, default=HERE / 'out', help='build folder, emptied first (default: firmware/out)')
    args = parser.parse_args()
    for name in ('sdk', 'slc', 'zap', 'gcc'):
        folder = getattr(args, name).resolve()
        if not (folder / getattr(args, name + '_holds')).is_file():
            parser.error(f'--{name}: no {getattr(args, name + "_holds")} in {folder}')
        setattr(args, name, folder)
    version = re.search(r'sdk_version:\s*"?([\d.]+)', (args.sdk / 'gecko_sdk.slcs').read_text())
    if not version or version[1] != SDK_VERSION:
        parser.error(f'--sdk: this needs Gecko SDK {SDK_VERSION}, not {version[1] if version else "an unknown version"}')

    out = args.out.resolve()
    marker = out / '.lidar-router-build'
    if out.exists():
        if any(out.iterdir()) and not marker.is_file():
            parser.error(f'--out: {out} has files that this script did not make')
        shutil.rmtree(out)
    project = out / 'project'
    (project / 'config/zcl').mkdir(parents=True)
    marker.touch()
    for name in ('app.c', 'lidar-router.slcp'):
        shutil.copy(HERE / name, project)
    shutil.copy(HERE / 'sl_iostream_usart_ctl_config.h', project / 'config')
    shutil.copy(args.sdk / SAMPLE / 'main.c', project)
    (project / 'config/zcl/zcl_config.zap').write_text(
        router_settings((args.sdk / SAMPLE / 'config/zcl/zcl_config.zap').read_text()))

    env = dict(os.environ, STUDIO_ADAPTER_PACK_PATH=str(args.zap), ARM_GCC_DIR=str(args.gcc))
    print('Generating the project')
    run([args.slc / 'slc', 'generate', '-s', args.sdk, '-p', 'lidar-router.slcp', '-d', 'build',
         '--with', CHIP, '-o', 'makefile', '--generator-timeout=180'], out / 'generate.log', cwd=project, env=env)
    if not (project / 'build/autogen/zap-config.h').is_file():
        raise SystemExit(f'ZAP made no settings, see {out / "generate.log"}')
    print('Compiling')
    run(['make', f'-j{os.cpu_count() or 1}', '-f', 'lidar-router.Makefile'], out / 'compile.log',
        cwd=project / 'build', env=env)

    import gbl
    flash = (project / 'build/build/debug/lidar-router.bin').read_bytes()
    image = gbl.build(gbl.segments(flash, 0), app_info=gbl.app_info_from_image(flash))
    gbl.parse(image)
    result = out / 'lidar-router.gbl'
    result.write_bytes(image)
    print(f'{result}\n{len(image)} bytes, sha256 {hashlib.sha256(image).hexdigest()}')


if __name__ == '__main__':
    main()
