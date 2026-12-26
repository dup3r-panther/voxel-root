#!/bin/bash
cd /home/void01x/otawork
python3 - <<'EOF'
import json
d = json.load(open('branches.json'))
ks = [b for b in d['branches'] if 'kernel' in b and ('5.15' in b or '13' in b)]
print('\n'.join(ks[:20]))
EOF
