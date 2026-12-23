"""Phone3DMouse: Autodesk Fusion 用アドイン。"""
import math
import time
import traceback

import adsk.core
import adsk.fusion

from . import phone3dmouse_core as core

EVENT_ID = "Phone3DMouse.Motion"

app = None
link = None
event = None
handler = None
pivot = None
fired_at = 0.0


def notify():
    """通信スレッドから呼ばれる。カメラはメインスレッドでしか触れないためイベントで渡す。"""
    global fired_at
    now = time.monotonic()
    if now - fired_at > 0.5:  # 処理待ちのイベントがあれば重ねて送らない (取りこぼし時は再送)
        fired_at = now
        app.fireCustomEvent(EVENT_ID)


class MotionHandler(adsk.core.CustomEventHandler):
    def notify(self, args):
        global fired_at, pivot
        fired_at = 0.0
        try:
            motion, views, ended = link.take()
            viewport = app.activeViewport
            if viewport:
                if motion:
                    apply_motion(viewport, motion)
                for name in views:
                    show_view(viewport, name)
            if ended or views:
                pivot = None
        except Exception:
            app.log("Phone3DMouse: " + traceback.format_exc())


def model_center():
    design = adsk.fusion.Design.cast(app.activeProduct)
    box = design.rootComponent.boundingBox if design else None
    if not box:
        return None
    low, high = box.minPoint, box.maxPoint
    center = ((low.x + high.x) / 2, (low.y + high.y) / 2, (low.z + high.z) / 2)
    return center if all(abs(c) < 1e6 for c in center) else None


def apply_motion(viewport, motion):
    global pivot
    camera = viewport.camera
    eye = (camera.eye.x, camera.eye.y, camera.eye.z)
    target = (camera.target.x, camera.target.y, camera.target.z)
    up = (camera.upVector.x, camera.upVector.y, camera.upVector.z)
    to_target = core.add(target, eye, -1)
    distance = math.sqrt(core.dot(to_target, to_target))
    forward = core.unit(to_target)
    if pivot is None:
        pivot = core.pivot_on_axis(eye, forward, model_center(), distance)

    ortho = camera.cameraType == adsk.core.CameraTypes.OrthographicCameraType
    width = 0.0
    if ortho:
        _, width, height = camera.getExtents()
    else:
        depth = core.dot(core.add(pivot, eye, -1), forward)
        height = 2 * depth * math.tan(camera.perspectiveAngle / 2)

    eye, forward, up, pivot, scale = core.move_camera(eye, forward, up, pivot, height, motion, not ortho)
    camera.isSmoothTransition = False
    camera.eye = adsk.core.Point3D.create(*eye)
    camera.target = adsk.core.Point3D.create(*(core.add(eye, forward, distance) if ortho else pivot))
    camera.upVector = adsk.core.Vector3D.create(*up)
    if ortho:
        camera.setExtents(width * scale, height * scale)
    viewport.camera = camera
    viewport.refresh()


def show_view(viewport, name):
    if name == "fit":
        viewport.fit()
        return
    kinds = adsk.core.ViewOrientations
    orientation = {
        "front": kinds.FrontViewOrientation,
        "back": kinds.BackViewOrientation,
        "left": kinds.LeftViewOrientation,
        "right": kinds.RightViewOrientation,
        "top": kinds.TopViewOrientation,
        "bottom": kinds.BottomViewOrientation,
        "iso": kinds.IsoTopRightViewOrientation,
    }.get(name)
    if orientation is None:
        return
    camera = viewport.camera
    camera.viewOrientation = orientation
    camera.isFitView = True
    camera.isSmoothTransition = True
    viewport.camera = camera


def run(context):
    global app, link, event, handler
    app = adsk.core.Application.get()
    app.unregisterCustomEvent(EVENT_ID)  # 前回異常終了したときの残り
    event = app.registerCustomEvent(EVENT_ID)
    handler = MotionHandler()
    event.add(handler)
    link = core.Link("fusion360", notify)
    link.start()


def stop(context):
    if link:
        link.stop()
    if event and handler:
        event.remove(handler)
    app.unregisterCustomEvent(EVENT_ID)
