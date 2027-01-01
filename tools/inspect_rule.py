#!/usr/bin/env python3
"""List likely skip controls in a local UIAutomator XML file or draft a scoped rule."""
import argparse
import json
import re
from pathlib import Path
from xml.etree import ElementTree

# Keep generated targets narrow. Refuse arbitrary captions, "关闭", and bare "跳过".
AD = re.compile(r'(?:跳过广告|关闭广告|skip ad|跳过[ （(]*[0-9]{1,2}[ ]*(?:秒|s)?[）)]?|[0-9]{1,2}[ ]*(?:秒|s)?[ ]*跳过)',re.I)
NAME = re.compile(r'[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+')
def candidates(path):
    if path.stat().st_size > 4 * 1024 * 1024:
        raise ValueError('XML 超过 4 MiB')
    data = path.read_bytes()
    if b'<!DOCTYPE' in data.upper():
        raise ValueError('请使用本机 UIAutomator 导出的 XML')
    root = ElementTree.fromstring(data)
    if any(n.get('password') == 'true' for n in root.iter('node')):
        raise ValueError('检测到密码框，请勿在敏感页面制作规则')
    for node in root.iter('node'):
        if node.get('enabled') != 'true' or node.get('visible-to-user') == 'false':
            continue
        for field, attr in [('text','text'),('desc','content-desc')]:
            value = node.get(attr,'')
            if AD.fullmatch(value):
                yield dict(appId=node.get('package',''),vid=node.get('resource-id','').split('/')[-1],
                           clickable=node.get('clickable')=='true',field=field,value=value)
                break

def generate(node, activity):
    if not NAME.fullmatch(node['appId']) or not NAME.fullmatch(activity):
        raise ValueError('请使用应用包名和 Activity 完整类名')
    if not node['clickable']:
        raise ValueError('该节点不可点击，请人工检查其可点击父节点')
    vid = node['vid']
    if vid and not re.fullmatch('[A-Za-z0-9_.-]+',vid):
        raise ValueError('控件 ID 需人工检查')
    label = node['value']
    pattern = re.sub('[0-9]{1,2}','[0-9]{1,2}',label)
    if pattern != label:
        pattern = pattern.replace('(', '[(]').replace(')', '[)]')
        expr = f"""[{node['field']}~="(?i){pattern}"]"""
    else:
        expr = f"""[{node['field']}="{label}"]"""
    selector = (f'[vid="{vid}"]' if vid else '') + '[clickable=true]' + expr
    return dict(name='自定义开屏广告',appId=node['appId'],activityIds=activity,
                matchTime=10000,actionMaximum=1,action='clickNode',matches=selector,
                excludeMatches='[text="确认订单" || text="绑定手机号"]')

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('xml', type=Path)
    parser.add_argument('--package',help='目标包名')
    parser.add_argument('--activity',help='给出完整 Activity 时输出 JSON，否则只列出候选按钮')
    args = parser.parse_args()
    try:
        nodes = [n for n in candidates(args.xml) if not args.package or n['appId']==args.package]
        if args.activity:
            if not args.package or len(nodes)!=1:
                parser.error('生成草稿需要 --package 和唯一的候选按钮')
            result = generate(nodes[0],args.activity)
        else:
            result = nodes
        print(json.dumps(result,ensure_ascii=False,indent=2))
    except (OSError,ElementTree.ParseError,ValueError) as e:
        parser.error(str(e))
