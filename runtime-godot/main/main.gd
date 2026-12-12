extends Node3D
## Escena principal de VertilRealms — Viewport 3D de Estudio en Tiempo Real.
## Provee cámara orbital táctil (órbita 1 dedo, zoom/paneo 2 dedos, ratón/rueda),
## iluminación y cielo de estudio PBR, grilla espacial estilo Blender,
## cesión automática al proyecto/juego cuando define su propio entorno o cámara,
## y auto-encuadre progresivo conforme el agente IA construye en vivo.

const STUDIO_ENV_NAME := "StudioEnvironment"
const STUDIO_KEY_LIGHT_NAME := "StudioKeyLight"
const STUDIO_FILL_LIGHT_NAME := "StudioFillLight"
const STUDIO_GRID_NAME := "StudioGrid"
const STUDIO_CAM_NAME := "StudioOrbitCamera"
const MIN_ORBIT_DISTANCE := 0.5
const MAX_ORBIT_DISTANCE := 10000.0

var _studio_env_node: WorldEnvironment = null
var _studio_env_res: Environment = null
var _studio_key_light: DirectionalLight3D = null
var _studio_fill_light: DirectionalLight3D = null
var _studio_grid: MeshInstance3D = null
var _studio_grid_mat: ShaderMaterial = null
var _studio_cam: Camera3D = null

# Estado de cámara orbital estilo Blender (Y-up)
var _target := Vector3.ZERO
var _desired_target := Vector3.ZERO
var _yaw := 0.65
var _desired_yaw := 0.65
var _pitch := -0.44
var _desired_pitch := -0.44
var _distance := 12.0
var _desired_distance := 12.0
var _auto_frame_enabled := true
var _grid_visible := true
var _prefer_game_camera := false

# Tracking multi-táctil (1 dedo orbita, 2 dedos pinch zoom + pan)
var _touches: Dictionary = {}
var _prev_pinch_dist := 0.0
var _prev_mid := Vector2.ZERO
var _orbit_mouse_active := false
var _pan_mouse_active := false
var _frames := 0


func _ready() -> void:
	_construir_entorno_estudio()
	_conectar_senales_puente()


func _construir_entorno_estudio() -> void:
	# 1. Entorno de estudio PBR con cielo sutil obsidiana-pizarra y ACES
	_studio_env_node = WorldEnvironment.new()
	_studio_env_node.name = STUDIO_ENV_NAME
	var env := Environment.new()
	env.background_mode = Environment.BG_SKY
	var sky := Sky.new()
	var sky_mat := ProceduralSkyMaterial.new()
	sky_mat.sky_top_color = Color(0.055, 0.075, 0.115)
	sky_mat.sky_horizon_color = Color(0.115, 0.140, 0.195)
	sky_mat.ground_bottom_color = Color(0.035, 0.042, 0.065)
	sky_mat.ground_horizon_color = Color(0.095, 0.115, 0.160)
	sky.sky_material = sky_mat
	env.sky = sky
	env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	env.ambient_light_energy = 0.65
	env.tonemap_mode = Environment.TONE_MAPPER_ACES
	env.glow_enabled = true
	env.glow_intensity = 0.35
	_studio_env_res = env
	_studio_env_node.environment = env
	add_child(_studio_env_node)

	# 2. Luz principal con sombras suaves + luz de relleno fría
	_studio_key_light = DirectionalLight3D.new()
	_studio_key_light.name = STUDIO_KEY_LIGHT_NAME
	_studio_key_light.light_color = Color(1.0, 0.96, 0.90)
	_studio_key_light.light_energy = 1.25
	_studio_key_light.shadow_enabled = true
	_studio_key_light.shadow_bias = 0.04
	_studio_key_light.directional_shadow_max_distance = 180.0
	_studio_key_light.rotation_degrees = Vector3(-42.0, 34.0, 0.0)
	add_child(_studio_key_light)

	_studio_fill_light = DirectionalLight3D.new()
	_studio_fill_light.name = STUDIO_FILL_LIGHT_NAME
	_studio_fill_light.light_color = Color(0.72, 0.84, 1.0)
	_studio_fill_light.light_energy = 0.38
	_studio_fill_light.shadow_enabled = false
	_studio_fill_light.rotation_degrees = Vector3(22.0, -140.0, 0.0)
	add_child(_studio_fill_light)

	# 3. Grilla espacial infinita basada en Shader (sin límites fijos ni colisión)
	_studio_grid = _crear_grilla_estudio()
	_studio_grid.name = STUDIO_GRID_NAME
	add_child(_studio_grid)

	# 4. Cámara orbital de estudio (rango amplio para mundos abiertos)
	_studio_cam = Camera3D.new()
	_studio_cam.name = STUDIO_CAM_NAME
	_studio_cam.fov = 52.0
	_studio_cam.near = 0.05
	_studio_cam.far = 4000.0
	_studio_cam.current = true
	add_child(_studio_cam)
	_actualizar_transform_camara(1.0)


func _crear_grilla_estudio() -> MeshInstance3D:
	var shader := Shader.new()
	shader.code = """
shader_type spatial;
render_mode unshaded, blend_mix, depth_draw_never, cull_disabled;

uniform vec3 grid_camera_pos = vec3(0.0, 0.0, 0.0);
uniform float grid_fade_radius = 260.0;
uniform float grid_distance = 12.0;
uniform vec4 minor_color : source_color = vec4(0.30, 0.36, 0.46, 0.28);
uniform vec4 major_color : source_color = vec4(0.46, 0.54, 0.68, 0.52);
uniform vec4 macro_color : source_color = vec4(0.60, 0.68, 0.82, 0.64);
uniform vec4 axis_x_color : source_color = vec4(1.0, 0.48, 0.05, 0.92);
uniform vec4 axis_z_color : source_color = vec4(0.36, 0.68, 0.98, 0.90);

varying vec3 v_world_pos;

void vertex() {
	v_world_pos = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz;
}

float grid_line(vec2 coord, float step_size, float thickness) {
	vec2 scaled = coord / step_size;
	vec2 deriv = max(fwidth(scaled), vec2(0.0001));
	vec2 grid = abs(fract(scaled - 0.5) - 0.5) / (deriv * thickness);
	float line = min(grid.x, grid.y);
	return 1.0 - min(line, 1.0);
}

void fragment() {
	vec2 xz = v_world_pos.xz;

	// Tres niveles de subdivisión según distancia para evitar moiré y dar escala en mundos grandes
	float l1 = grid_line(xz, 1.0, 1.05) * (1.0 - smoothstep(45.0, 150.0, grid_distance));
	float l10 = grid_line(xz, 10.0, 1.25) * (1.0 - smoothstep(450.0, 1600.0, grid_distance));
	float l100 = grid_line(xz, 100.0, 1.45) * smoothstep(65.0, 220.0, grid_distance);

	vec3 out_rgb = vec3(0.0);
	float out_a = 0.0;

	if (l1 > 0.001) {
		out_rgb = minor_color.rgb;
		out_a = l1 * minor_color.a;
	}
	if (l10 > 0.001) {
		out_rgb = mix(out_rgb, major_color.rgb, l10);
		out_a = max(out_a, l10 * major_color.a);
	}
	if (l100 > 0.001) {
		out_rgb = mix(out_rgb, macro_color.rgb, l100);
		out_a = max(out_a, l100 * macro_color.a);
	}

	// Ejes globales X (ámbar VertilRealms, z == 0) y Z (azul-plata, x == 0)
	vec2 axis_deriv = max(fwidth(xz), vec2(0.0001));
	float axis_x = 1.0 - min(abs(xz.y) / (axis_deriv.y * 1.9), 1.0);
	float axis_z = 1.0 - min(abs(xz.x) / (axis_deriv.x * 1.9), 1.0);
	if (axis_x > 0.001) {
		out_rgb = mix(out_rgb, axis_x_color.rgb, axis_x);
		out_a = max(out_a, axis_x * axis_x_color.a);
	}
	if (axis_z > 0.001) {
		out_rgb = mix(out_rgb, axis_z_color.rgb, axis_z);
		out_a = max(out_a, axis_z * axis_z_color.a);
	}

	// Degradación radial progresiva desde la cámara y suavizado hacia el horizonte
	float dist_cam = length(xz - grid_camera_pos.xz);
	float radial_fade = 1.0 - smoothstep(grid_fade_radius * 0.22, grid_fade_radius, dist_cam);
	vec3 to_cam_vec = grid_camera_pos - v_world_pos;
	float to_cam_len = max(length(to_cam_vec), 0.0001);
	float horizon_fade = smoothstep(0.015, 0.14, abs(to_cam_vec.y) / to_cam_len);

	float final_alpha = out_a * radial_fade * (0.35 + 0.65 * horizon_fade);
	if (final_alpha < 0.003) {
		discard;
	}
	ALBEDO = out_rgb;
	ALPHA = final_alpha;
}
"""
	var mat := ShaderMaterial.new()
	mat.shader = shader
	_studio_grid_mat = mat

	var plane := PlaneMesh.new()
	plane.size = Vector2(2.0, 2.0)

	var mi := MeshInstance3D.new()
	mi.mesh = plane
	mi.material_override = mat
	mi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	mi.extra_cull_margin = 512.0
	return mi


func _conectar_senales_puente() -> void:
	if GodotBridge != null and GodotBridge.has_method("registrar_viewport_estudio"):
		GodotBridge.registrar_viewport_estudio(self)


func _process(delta: float) -> void:
	_frames += 1
	if _frames == 60 and GodotBridge != null:
		var errores = JSON.parse_string(GodotBridge.dispatch_json("game_errors", "{}"))
		if errores is Dictionary and errores.get("total", 1) > 0:
			printerr("[runtime] errores acumulados: ", errores.get("errores", []))

	_sincronizar_cesion_escena()
	var factor := clampf(delta * 12.0, 0.0, 1.0)
	_actualizar_transform_camara(factor)


func _actualizar_transform_camara(factor: float) -> void:
	if _studio_cam == null or not is_instance_valid(_studio_cam):
		return
	_target = _target.lerp(_desired_target, factor)
	_yaw = lerpf(_yaw, _desired_yaw, factor)
	_pitch = lerpf(_pitch, _desired_pitch, factor)
	_distance = lerpf(_distance, _desired_distance, factor)

	var cos_p := cos(_pitch)
	var offset := Vector3(
		sin(_yaw) * cos_p,
		-sin(_pitch),
		cos(_yaw) * cos_p
	) * _distance
	_studio_cam.global_position = _target + offset
	_studio_cam.far = clampf(maxf(4000.0, _distance * 6.0), 4000.0, 32000.0)
	_studio_cam.near = clampf(_distance * 0.001, 0.05, 2.5)
	if _studio_cam.global_position.distance_to(_target) > 0.005:
		_studio_cam.look_at(_target, Vector3.UP)

	if _studio_key_light != null and is_instance_valid(_studio_key_light):
		_studio_key_light.directional_shadow_max_distance = clampf(_distance * 3.5, 150.0, 2500.0)

	_actualizar_grid_infinito()


func _actualizar_grid_infinito() -> void:
	if _studio_grid == null or not is_instance_valid(_studio_grid) or _studio_cam == null:
		return
	var cam_pos := _studio_cam.global_position
	var fade_radius := clampf(maxf(_distance * 4.5, absf(cam_pos.y) * 6.0 + 260.0), 260.0, 12000.0)
	var plane_half_extent := clampf(fade_radius * 1.45, 400.0, 18000.0)

	_studio_grid.global_position = Vector3(cam_pos.x, -0.002, cam_pos.z)
	_studio_grid.scale = Vector3(plane_half_extent, 1.0, plane_half_extent)

	if _studio_grid_mat != null:
		_studio_grid_mat.set_shader_parameter("grid_camera_pos", cam_pos)
		_studio_grid_mat.set_shader_parameter("grid_fade_radius", fade_radius)
		_studio_grid_mat.set_shader_parameter("grid_distance", _distance)


func _esta_jugando() -> bool:
	return get_tree().root.get_node_or_null(NodePath("GameRoot")) != null


func _sincronizar_cesion_escena() -> void:
	var jugando := _esta_jugando()
	if _studio_grid != null and is_instance_valid(_studio_grid):
		_studio_grid.visible = _grid_visible and not jugando

	# Si el proyecto o el juego definen su propio WorldEnvironment, ceder automáticamente
	var custom_env := _buscar_nodo_proyecto("WorldEnvironment", _studio_env_node)
	if _studio_env_node != null and is_instance_valid(_studio_env_node):
		if custom_env != null:
			_studio_env_node.environment = null
		elif _studio_env_node.environment == null:
			_studio_env_node.environment = _studio_env_res

	# Si el proyecto o el juego definen su propia DirectionalLight3D, atenuar las luces guía
	var custom_light := _buscar_nodo_proyecto("DirectionalLight3D", _studio_key_light)
	if custom_light == _studio_fill_light:
		custom_light = null
	var usar_luces_estudio := (custom_light == null)
	if _studio_key_light != null and is_instance_valid(_studio_key_light):
		_studio_key_light.visible = usar_luces_estudio
	if _studio_fill_light != null and is_instance_valid(_studio_fill_light):
		_studio_fill_light.visible = usar_luces_estudio

	# Cámara activa: ceder durante game_run o si el usuario elige cámara del proyecto
	var custom_cam := _buscar_camara_proyecto()
	if _studio_cam != null and is_instance_valid(_studio_cam):
		if (jugando or _prefer_game_camera) and custom_cam != null:
			custom_cam.current = true
			_studio_cam.current = false
		else:
			_studio_cam.current = true


func _buscar_nodo_proyecto(clase: String, ignorar: Node) -> Node:
	var root := get_tree().root
	return _buscar_recursivo(root, clase, ignorar)


func _buscar_recursivo(nodo: Node, clase: String, ignorar: Node) -> Node:
	if nodo != ignorar and nodo != _studio_fill_light and nodo != _studio_key_light and nodo != _studio_env_node:
		if nodo.get_class() == clase and nodo.is_inside_tree():
			return nodo
	for c in nodo.get_children():
		var found := _buscar_recursivo(c, clase, ignorar)
		if found != null:
			return found
	return null


func _buscar_camara_proyecto() -> Camera3D:
	var root := get_tree().root
	return _buscar_cam3d_recursivo(root) as Camera3D


func _buscar_cam3d_recursivo(nodo: Node) -> Node:
	if nodo is Camera3D and nodo != _studio_cam and nodo.is_inside_tree():
		return nodo
	for c in nodo.get_children():
		var found := _buscar_cam3d_recursivo(c)
		if found != null:
			return found
	return null


## ------------------------------------------------------ Gestos táctiles 3D

func _unhandled_input(event: InputEvent) -> void:
	if _esta_jugando() or _prefer_game_camera:
		return

	if event is InputEventScreenTouch:
		var te := event as InputEventScreenTouch
		if te.pressed:
			_touches[te.index] = te.position
			if _touches.size() == 2:
				var pts := _touches.values()
				_prev_pinch_dist = (pts[0] as Vector2).distance_to(pts[1] as Vector2)
				_prev_mid = ((pts[0] as Vector2) + (pts[1] as Vector2)) * 0.5
		else:
			_touches.erase(te.index)
			_prev_pinch_dist = 0.0
	elif event is InputEventScreenDrag:
		var de := event as InputEventScreenDrag
		_touches[de.index] = de.position
		if _touches.size() == 1:
			_auto_frame_enabled = false
			_aplicar_orbita(de.relative)
		elif _touches.size() >= 2:
			_auto_frame_enabled = false
			var pts := _touches.values()
			var p0 := pts[0] as Vector2
			var p1 := pts[1] as Vector2
			var dist := p0.distance_to(p1)
			var mid := (p0 + p1) * 0.5
			if _prev_pinch_dist > 1.0:
				var ratio := _prev_pinch_dist / maxf(1.0, dist)
				_desired_distance = clampf(_desired_distance * ratio, MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE)
				_aplicar_paneo(mid - _prev_mid)
			_prev_pinch_dist = dist
			_prev_mid = mid
	elif event is InputEventMagnifyGesture:
		var mg := event as InputEventMagnifyGesture
		_auto_frame_enabled = false
		_desired_distance = clampf(_desired_distance / maxf(0.2, mg.factor), MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE)
	elif event is InputEventMouseButton:
		var mb := event as InputEventMouseButton
		if mb.button_index == MOUSE_BUTTON_RIGHT or mb.button_index == MOUSE_BUTTON_LEFT:
			_orbit_mouse_active = mb.pressed
		elif mb.button_index == MOUSE_BUTTON_MIDDLE:
			_pan_mouse_active = mb.pressed
		elif mb.button_index == MOUSE_BUTTON_WHEEL_UP and mb.pressed:
			_auto_frame_enabled = false
			_desired_distance = clampf(_desired_distance * 0.88, MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE)
		elif mb.button_index == MOUSE_BUTTON_WHEEL_DOWN and mb.pressed:
			_auto_frame_enabled = false
			_desired_distance = clampf(_desired_distance * 1.14, MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE)
	elif event is InputEventMouseMotion:
		var mm := event as InputEventMouseMotion
		if _pan_mouse_active:
			_auto_frame_enabled = false
			_aplicar_paneo(mm.relative)
		elif _orbit_mouse_active:
			_auto_frame_enabled = false
			_aplicar_orbita(mm.relative)


func _aplicar_orbita(rel: Vector2) -> void:
	_desired_yaw -= rel.x * 0.0075
	_desired_pitch = clampf(_desired_pitch - rel.y * 0.0065, -1.42, 0.35)


func _aplicar_paneo(rel: Vector2) -> void:
	if _studio_cam == null:
		return
	var basis := _studio_cam.global_transform.basis
	var scale := _desired_distance * 0.0016
	_desired_target -= basis.x * (rel.x * scale)
	_desired_target += basis.y * (rel.y * scale)


## ---------------------------------------- Hooks desde GodotBridge / Studio

func notificar_mutacion_puente(herramienta: String, _args: Dictionary) -> void:
	_sincronizar_cesion_escena()
	if not _auto_frame_enabled:
		return
	var mutaciones_espaciales := [
		"node_create",
		"node_delete",
		"node_reparent",
		"node_set_property",
		"multimesh_populate",
		"chunk_stream_configure",
		"particles_emit_setup",
		"sandbox_restore",
	]
	if mutaciones_espaciales.has(herramienta):
		enfocar_escena_activa(false)


func ejecutar_comando_camara(args: Dictionary) -> Dictionary:
	var accion := String(args.get("accion", "focus")).strip_edges().to_lower()
	match accion:
		"focus":
			_auto_frame_enabled = true
			var ruta := String(args.get("ruta", "")).strip_edges()
			return enfocar_ruta_o_sandbox(ruta)
		"orbit":
			_auto_frame_enabled = false
			_desired_yaw += float(args.get("dyaw", 0.4))
			_desired_pitch = clampf(_desired_pitch + float(args.get("dpitch", 0.0)), -1.42, 0.35)
		"zoom":
			_auto_frame_enabled = false
			var factor := clampf(float(args.get("factor", 0.85)), 0.05, 25.0)
			_desired_distance = clampf(_desired_distance * factor, MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE)
		"pan":
			_auto_frame_enabled = false
			_aplicar_paneo(Vector2(float(args.get("dx", 0.0)), float(args.get("dy", 0.0))))
		"preset":
			var vista := String(args.get("vista", "perspective")).strip_edges().to_lower()
			match vista:
				"top":
					_desired_yaw = 0.0
					_desired_pitch = -1.38
				"front":
					_desired_yaw = 0.0
					_desired_pitch = -0.18
				"side":
					_desired_yaw = PI * 0.5
					_desired_pitch = -0.22
				_:
					_desired_yaw = 0.65
					_desired_pitch = -0.44
			_auto_frame_enabled = true
		"toggle_grid":
			_grid_visible = bool(args.get("visible", not _grid_visible))
		"camera_mode":
			var modo := String(args.get("modo", "studio")).strip_edges().to_lower()
			_prefer_game_camera = (modo == "game")
			_sincronizar_cesion_escena()
		_:
			return { "ok": false, "error": "Acción de cámara desconocida: %s" % accion }

	_actualizar_transform_camara(1.0)
	return {
		"ok": true,
		"accion": accion,
		"target": { "$type": "Vector3", "x": _desired_target.x, "y": _desired_target.y, "z": _desired_target.z },
		"distance": _desired_distance,
		"yaw": _desired_yaw,
		"pitch": _desired_pitch,
		"far": _studio_cam.far if _studio_cam != null else 4000.0,
		"near": _studio_cam.near if _studio_cam != null else 0.05,
		"infinite_grid": true,
		"max_orbit_distance": MAX_ORBIT_DISTANCE,
		"grid_visible": _grid_visible,
		"prefer_game_camera": _prefer_game_camera,
	}


func enfocar_escena_activa(force_snap: bool = false) -> void:
	enfocar_ruta_o_sandbox("", force_snap)


func enfocar_ruta_o_sandbox(ruta: String, force_snap: bool = true) -> Dictionary:
	var target_root: Node = null
	if ruta != "":
		target_root = get_tree().root.get_node_or_null(NodePath(ruta))
	if target_root == null:
		target_root = get_tree().root.get_node_or_null(NodePath("/root/VertilSandbox"))
	if target_root == null:
		target_root = get_tree().root.get_node_or_null(NodePath("/root/GameRoot"))

	if target_root == null:
		_desired_target = Vector3.ZERO
		_desired_distance = 12.0
		if force_snap:
			_actualizar_transform_camara(1.0)
		return {
			"ok": true,
			"framed": "origin",
			"distance": _desired_distance,
			"far": _studio_cam.far if _studio_cam != null else 4000.0,
			"infinite_grid": true,
		}

	var visual_pts: Array[Vector3] = []
	var fallback_pts: Array[Vector3] = []
	_recolectar_posiciones_3d(target_root, visual_pts, fallback_pts)
	var pts := visual_pts if not visual_pts.is_empty() else fallback_pts
	if pts.is_empty():
		if target_root is Node3D:
			_desired_target = (target_root as Node3D).global_position
		else:
			_desired_target = Vector3.ZERO
		_desired_distance = 11.0
	else:
		var min_v := pts[0]
		var max_v := pts[0]
		for p in pts:
			min_v = Vector3(minf(min_v.x, p.x), minf(min_v.y, p.y), minf(min_v.z, p.z))
			max_v = Vector3(maxf(max_v.x, p.x), maxf(max_v.y, p.y), maxf(max_v.z, p.z))
		_desired_target = (min_v + max_v) * 0.5
		var extent := max_v.distance_to(min_v)
		_desired_distance = clampf(maxf(8.5, extent * 1.35), 2.0, 8000.0)

	if force_snap:
		_actualizar_transform_camara(1.0)
	return {
		"ok": true,
		"framed": str(target_root.get_path()),
		"distance": _desired_distance,
		"far": _studio_cam.far if _studio_cam != null else 4000.0,
		"infinite_grid": true,
	}


func _recolectar_posiciones_3d(nodo: Node, visual_out: Array[Vector3], fallback_out: Array[Vector3]) -> void:
	if nodo is VisualInstance3D and nodo != _studio_grid:
		var vi := nodo as VisualInstance3D
		var aabb := vi.get_aabb()
		var xf := vi.global_transform
		if aabb.size == Vector3.ZERO:
			visual_out.append(xf.origin)
		else:
			var p := aabb.position
			var e := aabb.position + aabb.size
			visual_out.append(xf * Vector3(p.x, p.y, p.z))
			visual_out.append(xf * Vector3(e.x, p.y, p.z))
			visual_out.append(xf * Vector3(p.x, e.y, p.z))
			visual_out.append(xf * Vector3(e.x, e.y, p.z))
			visual_out.append(xf * Vector3(p.x, p.y, e.z))
			visual_out.append(xf * Vector3(e.x, p.y, e.z))
			visual_out.append(xf * Vector3(p.x, e.y, e.z))
			visual_out.append(xf * Vector3(e.x, e.y, e.z))
	elif nodo is Node3D and not (nodo is Light3D) and not (nodo is Camera3D) and nodo.get_child_count() == 0:
		fallback_out.append((nodo as Node3D).global_position)
	for c in nodo.get_children():
		_recolectar_posiciones_3d(c, visual_out, fallback_out)
