#!/usr/bin/env python3
"""Minimal RCON client: tools/rcon.py <password> <command>..."""
import socket, struct, sys, time

HOST, PORT = "127.0.0.1", 25575

def pack(req_id, kind, body):
    payload = struct.pack("<ii", req_id, kind) + body.encode("utf-8") + b"\x00\x00"
    return struct.pack("<i", len(payload)) + payload

def read(sock):
    raw = sock.recv(4)
    if len(raw) < 4:
        raise SystemExit("connection closed")
    (length,) = struct.unpack("<i", raw)
    data = b""
    while len(data) < length:
        chunk = sock.recv(length - len(data))
        if not chunk:
            raise SystemExit("connection closed mid-packet")
        data += chunk
    req_id, kind = struct.unpack("<ii", data[:8])
    return req_id, kind, data[8:-2].decode("utf-8", "replace")

def main():
    password, commands = sys.argv[1], sys.argv[2:]
    sock = socket.create_connection((HOST, PORT), timeout=20)
    sock.sendall(pack(1, 3, password))
    _, kind, _ = read(sock)
    if kind == -1:
        raise SystemExit("auth failed")
    for command in commands:
        sock.sendall(pack(2, 2, command))
        _, _, body = read(sock)
        print(f"> {command}\n{body}")
    sock.close()

main()
