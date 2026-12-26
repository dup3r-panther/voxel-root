#!/bin/bash
cd /home/void01x/otawork
grep -oE 'href="[^"]*"' gki-doc.html | grep -iE 'zip|boot|kernel|submitted' | head -20
