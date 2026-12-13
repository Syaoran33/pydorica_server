"""一把端口上服务多个主机名：靠 SNI 现场换证书。"""

from __future__ import annotations

import ipaddress
import ssl
from datetime import datetime, timedelta, timezone
from pathlib import Path

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID

VALID_DAYS = 3650


CA_CN = "pydorica Private Server CA"


def _ca(cert_dir: Path) -> tuple[Path, rsa.RSAPrivateKey, x509.Name]:
    crt, key_path = cert_dir / "pydorica-ca.crt", cert_dir / "pydorica-ca.key"
    name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, CA_CN)])
    if crt.exists() and key_path.exists():
        return crt, serialization.load_pem_private_key(key_path.read_bytes(), None), name
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    now = datetime.now(timezone.utc)
    cert = (
        x509.CertificateBuilder()
        .subject_name(name)
        .issuer_name(name)
        .public_key(key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(now - timedelta(days=1))
        .not_valid_after(now + timedelta(days=VALID_DAYS))
        .add_extension(x509.BasicConstraints(ca=True, path_length=0), critical=True)
        .add_extension(
            x509.KeyUsage(
                digital_signature=True,
                content_commitment=False,
                key_encipherment=True,
                data_encipherment=False,
                key_agreement=False,
                crl_sign=True,
                encipher_only=False,
                decipher_only=False,
                key_cert_sign=True,
            ),
            critical=True,
        )
        .sign(key, hashes.SHA256())
    )
    pem = cert.public_bytes(serialization.Encoding.PEM)
    crt.write_bytes(pem)
    key_path.write_bytes(
        key.private_bytes(
            serialization.Encoding.PEM,
            serialization.PrivateFormat.PKCS8,
            serialization.NoEncryption(),
        )
    )
    return crt, key, name


def _issue(host: str, cert_dir: Path) -> tuple[Path, Path]:
    ca_crt, ca_key, ca_name = _ca(cert_dir)
    crt, key_path = cert_dir / f"{host}.crt", cert_dir / f"{host}.key"
    chain = cert_dir / f"{host}.chain.crt"
    if crt.exists() and key_path.exists() and chain.exists():
        got = x509.load_pem_x509_certificate(crt.read_bytes())
        if got.issuer != got.subject:
            return chain, key_path
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    subj = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, host)])
    now = datetime.now(timezone.utc)
    try:
        san: list = [x509.IPAddress(ipaddress.ip_address(host))]
    except ValueError:
        san = [x509.DNSName(host)]
    cert = (
        x509.CertificateBuilder()
        .subject_name(subj)
        .issuer_name(ca_name)
        .public_key(key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(now - timedelta(days=1))
        .not_valid_after(now + timedelta(days=VALID_DAYS))
        .add_extension(x509.SubjectAlternativeName(san), critical=False)
        .add_extension(x509.BasicConstraints(ca=False, path_length=None), critical=True)
        .add_extension(
            x509.KeyUsage(
                digital_signature=True,
                content_commitment=False,
                key_encipherment=True,
                data_encipherment=False,
                key_agreement=False,
                crl_sign=False,
                encipher_only=False,
                decipher_only=False,
                key_cert_sign=False,
            ),
            critical=True,
        )
        .sign(ca_key, hashes.SHA256())
    )
    pem = cert.public_bytes(serialization.Encoding.PEM)
    crt.write_bytes(pem)
    chain.write_bytes(pem + ca_crt.read_bytes())
    key_path.write_bytes(
        key.private_bytes(
            serialization.Encoding.PEM,
            serialization.PrivateFormat.PKCS8,
            serialization.NoEncryption(),
        )
    )
    return chain, key_path


def _host_context(host: str, cert_dir: Path) -> ssl.SSLContext:
    crt, key = _issue(host, cert_dir)
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(certfile=str(crt), keyfile=str(key))
    ctx.minimum_version = ssl.TLSVersion.TLSv1_2
    return ctx


def server_context(hosts: tuple[str, ...], cert_dir: Path) -> ssl.SSLContext:
    cert_dir.mkdir(parents=True, exist_ok=True)
    by_host = {h: _host_context(h, cert_dir) for h in hosts}

    def sni_callback(conn: ssl.SSLObject, server_name: str | None, _original):
        if server_name is None:
            return
        ctx = by_host.get(server_name)
        if ctx is None:
            print(f"NEED-CERT {server_name}", flush=True)
            return
        conn.context = ctx

    outer = by_host[hosts[0]]
    outer.sni_callback = sni_callback
    print(f"per-host CN certs: {sorted(by_host)}", flush=True)
    return outer
