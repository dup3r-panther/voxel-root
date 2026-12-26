#!/bin/bash
grep -o 'href="[^"]*"' /tmp/ota-listing.html | sed 's/href="//;s/"$//' | grep -v '^/' | head -40
