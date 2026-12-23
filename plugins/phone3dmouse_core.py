"""Phone3DMouse: 各CADアドインの共通部分 (受信サーバーとの通信とカメラ計算)。

回転・移動は「画面上でモデルがどう動いて見えるか」で表す。詳細は Protocol.kt を参照。
"""
import math
import socket
import threading

PORT = 47800
RETRY_SECONDS = 2.0


class Link:
    """受信サーバーに接続し続け、届いた動きを溜めておく。

    CADの描画が遅れても操作が遅延しないよう、未処理の動きは1つにまとめる。
    """

    def __init__(self, app, on_ready=None):
        self._app = app
        self._on_ready = on_ready
        self._lock = threading.Lock()
        self._stop = threading.Event()
        self._sock = None
        self._motion = None
        self._views = []
        self._ended = False
        self._thread = threading.Thread(target=self._run, name="Phone3DMouse", daemon=True)

    def start(self):
        self._thread.start()

    def stop(self):
        self._stop.set()
        sock = self._sock
        if sock:
            try:
                sock.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
        self._thread.join(3)

    def take(self):
        """(動き or None, 視点名のリスト, 操作が終わったか) を取り出して空にする。"""
        with self._lock:
            result = (self._motion, self._views, self._ended)
            self._motion, self._views, self._ended = None, [], False
        return result

    def feed(self, line):
        parts = line.split()
        with self._lock:
            if len(parts) == 7 and parts[0] == "m":
                values = [float(p) for p in parts[1:]]
                old = self._motion or [0.0] * 6
                self._motion = [a + b for a, b in zip(old, values)]
            elif len(parts) == 2 and parts[0] == "view":
                self._views.append(parts[1])
            elif parts == ["end"]:
                self._ended = True
            else:
                return
        if self._on_ready:
            self._on_ready()

    def _run(self):
        while not self._stop.is_set():
            try:
                with socket.create_connection(("127.0.0.1", PORT), timeout=2) as sock:
                    sock.settimeout(None)
                    self._sock = sock
                    sock.sendall(("app %s\n" % self._app).encode())
                    with sock.makefile("r", encoding="utf-8") as lines:
                        for line in lines:
                            if self._stop.is_set():
                                break
                            self.feed(line)
            except (OSError, ValueError):
                pass
            self._sock = None
            self._stop.wait(RETRY_SECONDS)


def add(a, b, k=1.0):
    return (a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k)


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def unit(a):
    n = math.sqrt(dot(a, a))
    return (a[0] / n, a[1] / n, a[2] / n)


def rotate(v, axis, angle):
    """単位ベクトル axis まわりに v を回す (ロドリゲスの公式)。"""
    c, s = math.cos(angle), math.sin(angle)
    r = add((v[0] * c, v[1] * c, v[2] * c), cross(axis, v), s)
    return add(r, axis, dot(axis, v) * (1 - c))


def pivot_on_axis(eye, forward, center, fallback):
    """視線上でモデル中心と同じ奥行きの点。画面中央の物を軸に回すために使う。"""
    depth = dot(add(center, eye, -1), forward) if center else fallback
    if depth <= 0:
        depth = fallback
    return add(eye, forward, depth)


def move_camera(eye, forward, up, pivot, height, motion, dolly):
    """動きをカメラに適用し (eye, forward, up, pivot, 表示範囲の倍率) を返す。

    height: pivot の奥行きで画面に見えている高さ
    dolly : 透視投影のとき True。拡大をカメラの前進で行う
    """
    tx, ty, tz, rx, ry, rz = motion
    f = unit(forward)
    r = unit(cross(f, up))
    u = cross(r, f)

    # モデルを右へ動かす = カメラを左へ動かす
    shift = add((r[0] * tx, r[1] * tx, r[2] * tx), u, ty)
    eye = add(eye, shift, -height)
    pivot = add(pivot, shift, -height)

    angle = math.sqrt(rx * rx + ry * ry + rz * rz)
    if angle > 1e-9:
        axis = add(add((r[0] * rx, r[1] * rx, r[2] * rx), u, ry), f, -rz)
        axis = unit(axis)
        eye = add(pivot, rotate(add(eye, pivot, -1), axis, -angle))
        f = rotate(f, axis, -angle)
        u = rotate(u, axis, -angle)

    scale = math.exp(-tz)
    if dolly:
        eye = add(pivot, add(eye, pivot, -1), scale)
    return eye, f, u, pivot, scale
