import hashlib
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
from cryptography.hazmat.primitives import padding
from cryptography.hazmat.backends import default_backend
import sys
import json
import os

password = "1234"
key = hashlib.sha256(password.encode()).digest()

file_path = './koala_backup_2026-02-21.koala'

with open(file_path, 'rb') as f:
    data = f.read()

iv = data[:16]
ciphertext = data[16:]

# Debug: Print hex of IV and first block of ciphertext
print(f"IV: {iv.hex()}")
print(f"Key: {key.hex()}")

# Strategy 3: Dart 'encrypt' package `AES` might use a specific padding or mode tweak.
# The code said `encrypt.AES(key)`. Default mode is SIC. Padding is PKCS7 by default in Encrypter?
# `Encrypter(AES(key))` uses `AES` algorithm.
# The `AES` class in `encrypt` defaults to `AESMode.sic` and `padding: null` (No padding for CTR).
# BUT, `Encrypter` class MIGHT add padding?
# No, Encrypter calls `algo.encrypt`.
# If mode is SIC (CTR), padding is usually NOT used.
# However, my previous CTR attempt failed with "Extra data". 
# This means `json.loads` parsed SOMETHING but found more data at the end.
# This usually implies the decryption worked but the result has garbage at the end? 
# Or `json.loads` is strict.
# Let's inspect the "Extra data" output.

try:
    print("Attempting AES-CTR (SIC) again with loose JSON parsing...")
    cipher = Cipher(algorithms.AES(key), modes.CTR(iv), backend=default_backend())
    decryptor = cipher.decryptor()
    plaintext = decryptor.update(ciphertext) + decryptor.finalize()
    
    plaintext_str = plaintext.decode('utf-8', errors='ignore')
    # Look for the end of the JSON object
    # It likely starts with '{'
    start_idx = plaintext_str.find('{')
    if start_idx == -1:
        print("No JSON start found.")
    else:
        # Try to parse just the valid JSON part if possible, or print the first 100 chars
        print(f"First 100 chars: {plaintext_str[start_idx:start_idx+100]}")
        # "Extra data" means we have valid JSON + junk.
        # Maybe the backup includes a hash/checksum at the end?
        # Or maybe I should just parse up to the last '}'?
        
        last_idx = plaintext_str.rfind('}')
        if last_idx != -1:
            clean_json = plaintext_str[start_idx:last_idx+1]
            try:
                json_data = json.loads(clean_json)
                print("Success with AES-CTR (Trimmed)!")
                with open('decrypted_koala.json', 'w') as f:
                    json.dump(json_data, f, indent=2)
                sys.exit(0)
            except Exception as e:
                print(f"Trimmed parsing failed: {e}")

except Exception as e:
    print(f"AES-CTR failed: {e}")
