#!/bin/bash
# Create the Play upload key. Not the app-signing key: Play App Signing holds
# that one. Back both files up; losing the upload key means a Play reset request.
set -euo pipefail
umask 077
cd "$(dirname "$0")/../android"

KS="emmaus-upload.jks"
PROPS="keystore.properties"

if [ -f "$KS" ]; then
  echo "$KS already exists; leaving it alone."
  exit 0
fi

PASS="${EMMAUS_UPLOAD_PASSWORD:-$(openssl rand -base64 24 | tr -d '/+=' | cut -c1-24)}"
keytool -genkeypair \
  -keystore "$KS" -alias emmaus -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" \
  -dname "CN=Emmaus Upload, O=Helioryn, C=US"

cat > "$PROPS" <<PROPS
storeFile=$KS
storePassword=$PASS
keyAlias=emmaus
keyPassword=$PASS
PROPS

echo "Created android/$KS and android/$PROPS (both gitignored)."
echo "Store the password somewhere safe: it is in $PROPS for the build only."
echo "Play -> App integrity -> App signing lets you reset a lost upload key once."
