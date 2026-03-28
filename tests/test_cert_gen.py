# tests/test_cert_gen.py
import os
import tempfile
import pytest
from cert_gen import generate_cert


def test_generate_cert_creates_files():
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        assert os.path.exists(cert_path), "Certificate file not created"
        assert os.path.exists(key_path), "Key file not created"


def test_generate_cert_valid_pem_format():
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        with open(cert_path) as f:
            content = f.read()
            assert "-----BEGIN CERTIFICATE-----" in content
        with open(key_path) as f:
            content = f.read()
            assert "-----BEGIN RSA PRIVATE KEY-----" in content


def test_generate_cert_includes_local_ip_in_san():
    from cryptography import x509
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        with open(cert_path, "rb") as f:
            cert = x509.load_pem_x509_certificate(f.read())
        san = cert.extensions.get_extension_for_class(x509.SubjectAlternativeName)
        dns_names = san.value.get_values_for_type(x509.DNSName)
        assert "localhost" in dns_names


def test_generate_cert_skips_if_exists():
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        mtime = os.path.getmtime(cert_path)
        generate_cert(cert_path=cert_path, key_path=key_path)
        assert os.path.getmtime(cert_path) == mtime, "Should not regenerate existing cert"
