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

if not os.path.exists(file_path):
    print(f"File not found: {file_path}")
    sys.exit(1)

with open(file_path, 'rb') as f:
    data = f.read()

iv = data[:16]
ciphertext = data[16:]

# Try AES-SIC (CTR) first (Dart encrypt default)
try:
    print("Attempting AES-CTR (SIC)...")
    # In Dart encrypt, SIC mode uses the IV as the initial counter/nonce.
    # Typically CTR mode requires a nonce (often same size as block or similar). 
    # Dart encrypt implementation uses the IV bytes directly.
    cipher = Cipher(algorithms.AES(key), modes.CTR(iv), backend=default_backend())
    decryptor = cipher.decryptor()
    plaintext = decryptor.update(ciphertext) + decryptor.finalize()
    
    # Try to decode
    json_str = plaintext.decode('utf-8')
    json_data = json.loads(json_str)
    
    print("Success with AES-CTR!")
    with open('decrypted_koala.json', 'w') as f:
        json.dump(json_data, f, indent=2)
    print("Decrypted data saved to decrypted_koala.json")
    
    # Print summary
    print(f"Version: {json_data.get('version')}")
    print(f"Timestamp: {json_data.get('timestamp')}")
    boxes = json_data.get('boxes', {})
    for box_name, items in boxes.items():
        if isinstance(items, list):
            print(f" - {box_name}: {len(items)} items")
        else:
            print(f" - {box_name}: {type(items)}")
            
    sys.exit(0)
except Exception as e:
    print(f"AES-CTR failed: {e}")

# Try AES-CBC
try:
    print("Attempting AES-CBC...")
    cipher = Cipher(algorithms.AES(key), modes.CBC(iv), backend=default_backend())
    decryptor = cipher.decryptor()
    padded_plaintext = decryptor.update(ciphertext) + decryptor.finalize()
    
    unpadder = padding.PKCS7(128).unpadder()
    plaintext = unpadder.update(padded_plaintext) + unpadder.finalize()
    
    json_str = plaintext.decode('utf-8')
    json_data = json.loads(json_str)
    
    print("Success with AES-CBC!")
    with open('decrypted_koala.json', 'w') as f:
        json.dump(json_data, f, indent=2)
    sys.exit(0)
except Exception as e:
    print(f"AES-CBC failed: {e}")

print("Decryption failed.")
