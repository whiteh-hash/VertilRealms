extends Node
## Suite headless para verificar el Viewport 3D real de VertilRealms (main.tscn / main.gd):
## 1. Grilla de referencia infinita por ShaderMaterial sin límites de ±32m ni colisión física.
## 2. Cámara orbital sin topes artificiales de 95m/120m ni clipping far=600m.
## 3. Creación y encuadre real de mundos extensos (> 1.5 km) en /root/VertilSandbox.
## 4. Cesión automática de entorno/luces/cámara al proyecto o partida (game_run).

var _checks := 0
var _failures := 0
var _details: Array = []


func _ready() -> void:
	await get_tree().process_frame
	await _run_all()
	var report := { "pruebas": _checks, "fallos": _failures, "detalle": _details }
	print("REPORTE_STUDIO_VIEWPORT_JSON:" + JSON.stringify(report))
	print("SUITE_STUDIO_VIEWPORT: %d pruebas, %d fallos" % [_checks, _failures])
	get_tree().quit(1 if _failures > 0 else 0)


func _check(name: String, cond: bool, detail: String = "") -> void:
	_checks += 1
	if cond:
		print("  OK  [Viewport] ", name)
	else:
		_failures += 1
		_details.append({ "prueba": name, "detalle": detail })
		printerr("  FALLO  [Viewport] ", name, " — ", detail)


func _call(tool_name: String, args: Dictionary = {}) -> Dictionary:
	var parsed = JSON.parse_string(GodotBridge.dispatch_json(tool_name, JSON.stringify(args)))
	return parsed if parsed is Dictionary else { "ok": false, "error": "invalid json" }


func _run_all() -> void:
	print("== Suite Viewport 3D — Grilla Infinita y Mundos Abiertos ==")
	var principal_packed := load("res://main/main.tscn") as PackedScene
	var principal := principal_packed.instantiate() as Node3D
	get_tree().root.add_child(principal)
	await get_tree().process_frame

	var grid := principal.get_node_or_null("StudioGrid") as MeshInstance3D
	var cam := principal.get_node_or_null("StudioOrbitCamera") as Camera3D
	_check("StudioGrid usa PlaneMesh + ShaderMaterial sin cuerpo físico",
		grid != null and grid.mesh is PlaneMesh and grid.material_override is ShaderMaterial
		and grid.get_child_count() == 0)

	_check("StudioOrbitCamera arranca activa con clipping far >= 4000m",
		cam != null and cam.current and cam.far >= 4000.0)

	# Crear /root/VertilSandbox con nodos reales muy fuera de los antiguos 32m (a ±1500m)
	var r_root := _call("node_create", { "padre": "/root", "clase": "Node3D", "nombre": "VertilSandbox" })
	var r_west := _call("node_create", { "padre": "/root/VertilSandbox", "clase": "MeshInstance3D", "nombre": "WestPeak" })
	var r_west_mesh := _call("node_set_property", {
		"ruta": "/root/VertilSandbox/WestPeak",
		"propiedad": "mesh",
		"valor": { "$type": "BoxMesh", "size": { "$type": "Vector3", "x": 80.0, "y": 120.0, "z": 80.0 } },
	})
	var r_west_pos := _call("node_set_property", {
		"ruta": "/root/VertilSandbox/WestPeak",
		"propiedad": "position",
		"valor": { "$type": "Vector3", "x": -1500.0, "y": 60.0, "z": -900.0 },
	})
	var r_east := _call("node_create", { "padre": "/root/VertilSandbox", "clase": "MeshInstance3D", "nombre": "EastHarbor" })
	var r_east_mesh := _call("node_set_property", {
		"ruta": "/root/VertilSandbox/EastHarbor",
		"propiedad": "mesh",
		"valor": { "$type": "BoxMesh", "size": { "$type": "Vector3", "x": 100.0, "y": 40.0, "z": 100.0 } },
	})
	var r_east_pos := _call("node_set_property", {
		"ruta": "/root/VertilSandbox/EastHarbor",
		"propiedad": "position",
		"valor": { "$type": "Vector3", "x": 1500.0, "y": 20.0, "z": 900.0 },
	})
	_check("Objetos creados a ±1500m existen en /root/VertilSandbox real",
		bool(r_root.get("ok", false)) and bool(r_west.get("ok", false)) and bool(r_west_mesh.get("ok", false))
		and bool(r_west_pos.get("ok", false)) and bool(r_east.get("ok", false))
		and bool(r_east_mesh.get("ok", false)) and bool(r_east_pos.get("ok", false)))

	# Encuadrar mundo extenso: debe superar ampliamente el antiguo límite de 95m/120m
	var r_focus := _call("studio_camera_control", { "accion": "focus" })
	var ev_focus: Dictionary = r_focus.get("evidencia", {})
	var focus_dist := float(ev_focus.get("distance", 0.0))
	var focus_far := float(ev_focus.get("far", 0.0))
	_check("focus encuadra mundo >3km sin tope de 95m y extiende clipping far",
		bool(r_focus.get("ok", false)) and focus_dist > 1000.0 and focus_far >= focus_dist * 4.0,
		"distance=%s far=%s" % [str(focus_dist), str(focus_far)])

	# Alejar con zoom mucho más allá de 120m y verificar que la grilla acompaña a la cámara
	var r_zoom := _call("studio_camera_control", { "accion": "zoom", "factor": 2.0 })
	var ev_zoom: Dictionary = r_zoom.get("evidencia", {})
	_check("zoom permite superar 120m en mundos abiertos",
		bool(r_zoom.get("ok", false)) and float(ev_zoom.get("distance", 0.0)) > 2000.0)

	_call("studio_camera_control", { "accion": "pan", "dx": 400.0, "dy": -120.0 })
	await get_tree().process_frame
	var dx_grid := absf(grid.global_position.x - cam.global_position.x)
	var dz_grid := absf(grid.global_position.z - cam.global_position.z)
	_check("StudioGrid acompaña a la cámara en XZ sin desaparecer al desplazarse",
		dx_grid < 1.0 and dz_grid < 1.0 and grid.scale.x >= 400.0,
		"dx=%s dz=%s scale=%s" % [str(dx_grid), str(dz_grid), str(grid.scale.x)])

	# Toggle grid funciona
	var r_hide := _call("studio_camera_control", { "accion": "toggle_grid", "visible": false })
	await get_tree().process_frame
	_check("toggle_grid oculta StudioGrid",
		bool(r_hide.get("ok", false)) and not grid.visible)
	_call("studio_camera_control", { "accion": "toggle_grid", "visible": true })
	await get_tree().process_frame

	# Cesión de entorno al proyecto
	var studio_env := principal.get_node("StudioEnvironment") as WorldEnvironment
	_call("environment_setup", { "padre": "/root/VertilSandbox", "nombre": "WorldEnv", "background_mode": "sky" })
	await get_tree().process_frame
	_check("StudioEnvironment cede cuando el proyecto define WorldEnvironment",
		studio_env.environment == null)

	_call("node_delete", { "ruta": "/root/VertilSandbox" })
	await get_tree().process_frame
	_check("StudioEnvironment se restaura al limpiar /root/VertilSandbox",
		studio_env.environment != null)

	principal.free()
