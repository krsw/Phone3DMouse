"""Phone3DMouse: FreeCAD 用アドオン。"""
import math
import traceback

import FreeCAD
import FreeCADGui
from pivy import coin
from PySide import QtCore

import phone3dmouse_core as core

_link = None
_timer = None
_pivot = None


def start():
    global _link, _timer
    if _link:
        return
    _link = core.Link("freecad")
    _link.start()
    _timer = QtCore.QTimer()
    _timer.timeout.connect(_poll)
    _timer.start(10)
    QtCore.QCoreApplication.instance().aboutToQuit.connect(stop)


def stop():
    global _link, _timer
    if _timer:
        _timer.stop()
    if _link:
        _link.stop()
    _link = _timer = None


def _poll():
    global _pivot
    motion, views, ended = _link.take()
    if not (motion or views or ended):
        return
    try:
        document = FreeCADGui.ActiveDocument
        view = document.ActiveView if document else None
        if hasattr(view, "getCameraNode"):  # 表計算などのビューは対象外
            if motion:
                apply_motion(view, motion)
            for name in views:
                show_view(view, name)
        if ended or views:
            _pivot = None
    except Exception:
        FreeCAD.Console.PrintError("Phone3DMouse: " + traceback.format_exc() + "\n")


def _model_center(view):
    action = coin.SoGetBoundingBoxAction(view.getViewer().getSoRenderManager().getViewportRegion())
    action.apply(view.getSceneGraph())
    box = action.getBoundingBox()
    return None if box.isEmpty() else tuple(box.getCenter().getValue())


def apply_motion(view, motion):
    global _pivot
    camera = view.getCameraNode()
    rotation = camera.orientation.getValue()
    forward = tuple(rotation.multVec(coin.SbVec3f(0, 0, -1)).getValue())
    up = tuple(rotation.multVec(coin.SbVec3f(0, 1, 0)).getValue())
    eye = tuple(camera.position.getValue().getValue())
    if _pivot is None:
        _pivot = core.pivot_on_axis(eye, forward, _model_center(view), camera.focalDistance.getValue())

    ortho = camera.isOfType(coin.SoOrthographicCamera.getClassTypeId())
    if ortho:
        height = camera.height.getValue()
    else:
        depth = core.dot(core.add(_pivot, eye, -1), forward)
        height = 2 * depth * math.tan(camera.heightAngle.getValue() / 2)

    eye, f, u, _pivot, scale = core.move_camera(eye, forward, up, _pivot, height, motion, not ortho)
    r = core.cross(f, u)
    matrix = coin.SbMatrix(
        r[0], r[1], r[2], 0,
        u[0], u[1], u[2], 0,
        -f[0], -f[1], -f[2], 0,
        0, 0, 0, 1,
    )
    camera.orientation.setValue(coin.SbRotation(matrix))
    camera.position.setValue(*eye)
    camera.focalDistance.setValue(core.dot(core.add(_pivot, eye, -1), f))
    if ortho:
        camera.height.setValue(height * scale)


def show_view(view, name):
    method = {
        "front": "viewFront", "back": "viewRear", "left": "viewLeft", "right": "viewRight",
        "top": "viewTop", "bottom": "viewBottom", "iso": "viewIsometric", "fit": "fitAll",
    }.get(name)
    if method:
        getattr(view, method)()
