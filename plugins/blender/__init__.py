"""Phone3DMouse: Blender 用アドオン。"""
import math
import traceback

import bpy
from mathutils import Euler, Matrix, Vector

from . import phone3dmouse_core as core

bl_info = {
    "name": "Phone3DMouse",
    "description": "Use your phone as a 3D mouse / スマートフォンを3Dマウスの代わりに使う",
    "version": (1, 0, 0),
    "blender": (4, 0, 0),
    "category": "3D View",
}

SENSOR = 72.0  # Blenderの3Dビューは焦点距離に対して72mm幅として表示範囲を決める

_link = None


def _find_view():
    """一番大きい3Dビューを操作対象にする。"""
    found = [
        (area.width * area.height, window, area)
        for window in bpy.context.window_manager.windows
        for area in window.screen.areas
        if area.type == "VIEW_3D"
    ]
    if not found:
        return None
    _, window, area = max(found, key=lambda item: item[0])
    region = next(r for r in area.regions if r.type == "WINDOW")
    return window, area, region


def _poll():
    if _link is None:
        return None
    motion, views, _ = _link.take()
    if motion or views:
        try:
            view = _find_view()
            if view:
                if motion:
                    apply_motion(view, motion)
                for name in views:
                    show_view(view, name)
        except Exception:
            traceback.print_exc()
    return 0.01


def _leave_fixed_view(view3d):
    """カメラ視点や正面図などの固定ビューから、自由に回せるビューへ移る。"""
    if view3d.view_perspective == "CAMERA":
        view3d.view_perspective = "PERSP"
    elif view3d.is_orthographic_side_view:
        view3d.is_orthographic_side_view = False
        if bpy.context.preferences.inputs.use_auto_perspective:
            view3d.view_perspective = "PERSP"


def apply_motion(view, motion):
    _, area, region = view
    space = area.spaces.active
    view3d = space.region_3d
    if view3d.view_perspective == "CAMERA" or any(motion[3:]):
        _leave_fixed_view(view3d)

    # Blenderのビューは注視点・向き・距離で決まるので、注視点をそのまま回転中心にする
    rotation = view3d.view_rotation
    distance = view3d.view_distance
    pivot = view3d.view_location
    forward = rotation @ Vector((0, 0, -1))
    up = rotation @ Vector((0, 1, 0))
    eye = pivot - forward * distance
    height = distance * SENSOR / space.lens * region.height / max(region.width, region.height)

    _, f, u, pivot, scale = core.move_camera(
        tuple(eye), tuple(forward), tuple(up), tuple(pivot), height, motion, True)
    if any(motion[3:]):
        f, u = Vector(f), Vector(u)
        view3d.view_rotation = Matrix((f.cross(u), u, -f)).transposed().to_quaternion()
    view3d.view_location = pivot
    view3d.view_distance = min(max(distance * scale, 1e-4), 1e6)
    area.tag_redraw()


def show_view(view, name):
    window, area, region = view
    view3d = area.spaces.active.region_3d
    if name == "iso":
        _leave_fixed_view(view3d)
        view3d.view_rotation = Euler((math.atan(math.sqrt(2)), 0, math.radians(45))).to_quaternion()
        area.tag_redraw()
        return
    with bpy.context.temp_override(window=window, area=area, region=region):
        if name == "fit":
            bpy.ops.view3d.view_all()
        elif name in ("front", "back", "left", "right", "top", "bottom"):
            bpy.ops.view3d.view_axis(type=name.upper())


def register():
    global _link
    _link = core.Link("blender")
    _link.start()
    bpy.app.timers.register(_poll, persistent=True)


def unregister():
    global _link
    if bpy.app.timers.is_registered(_poll):
        bpy.app.timers.unregister(_poll)
    if _link:
        _link.stop()
    _link = None
