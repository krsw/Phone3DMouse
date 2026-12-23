import math
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import phone3dmouse_core as core

# 原点を +Z 側から見る。画面の右=+X、上=+Y
EYE, FORWARD, UP, ORIGIN = (0, 0, 10), (0, 0, -1), (0, 1, 0), (0, 0, 0)


def screen(point, camera):
    """モデル上の点が画面のどこに見えるか (右, 上, 手前)。"""
    eye, f, u = camera[:3]
    d = core.add(point, eye, -1)
    return core.dot(d, core.cross(f, u)), core.dot(d, u), -core.dot(d, f)


class MoveCameraTest(unittest.TestCase):
    def move(self, dolly=False, **axes):
        motion = [axes.get(k, 0.0) for k in ("tx", "ty", "tz", "rx", "ry", "rz")]
        return core.move_camera(EYE, FORWARD, UP, ORIGIN, 4.0, motion, dolly)

    def test_pan_moves_model_with_finger(self):
        x, y, _ = screen(ORIGIN, self.move(tx=0.5, ty=0.25))
        self.assertAlmostEqual(x, 2.0)
        self.assertAlmostEqual(y, 1.0)

    def test_orbit_right_moves_front_of_model_right(self):
        x, y, _ = screen((0, 0, 1), self.move(ry=0.3))
        self.assertAlmostEqual(x, math.sin(0.3))
        self.assertAlmostEqual(y, 0)

    def test_orbit_down_moves_front_of_model_down(self):
        x, y, _ = screen((0, 0, 1), self.move(rx=0.3))
        self.assertAlmostEqual(x, 0)
        self.assertAlmostEqual(y, -math.sin(0.3))

    def test_roll_turns_model_counterclockwise(self):
        x, y, _ = screen((1, 0, 0), self.move(rz=0.3))
        self.assertAlmostEqual(x, math.cos(0.3))
        self.assertAlmostEqual(y, math.sin(0.3))

    def test_zoom(self):
        *_, scale = self.move(tz=math.log(2))
        self.assertAlmostEqual(scale, 0.5)
        eye = self.move(dolly=True, tz=math.log(2))[0]
        self.assertAlmostEqual(eye[2], 5.0)

    def test_basis_stays_orthonormal(self):
        camera = (EYE, FORWARD, UP, ORIGIN)
        for _ in range(5000):
            camera = core.move_camera(*camera, 4.0, (0, 0, 0, 0.03, 0.02, 0.01), False)[:4]
        eye, f, u, _ = camera
        self.assertAlmostEqual(core.dot(f, u), 0)
        self.assertAlmostEqual(core.dot(f, f), 1)
        self.assertAlmostEqual(core.dot(eye, eye), 100, places=5)


class LinkTest(unittest.TestCase):
    def test_pending_motion_is_merged(self):
        link = core.Link("test")
        link.feed("m 0.1 0 0 0 0 0")
        link.feed("m 0.2 0 0 0 0.5 0")
        link.feed("view top")
        motion, views, ended = link.take()
        self.assertAlmostEqual(motion[0], 0.3)
        self.assertAlmostEqual(motion[4], 0.5)
        self.assertEqual((views, ended), (["top"], False))
        self.assertEqual(link.take(), (None, [], False))


if __name__ == "__main__":
    unittest.main()
