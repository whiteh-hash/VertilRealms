class_name UnboundSpatialAudioFx
extends RefCounted
## SpatialAudioFx (Fase 2 Opt-In) — Audio posicional 2D/3D y SFX conectados a señales.


static func create_or_update_spatial(parent: Node, name_str: String, dimension: String, cfg: Dictionary, pos: Variant) -> Dictionary:
    var dim := dimension.strip_edges().to_lower()
    if dim != "2d" and dim != "3d":
        return { "ok": false, "error": "dimension debe ser '2d' o '3d': %s" % dimension }

    var bus := String(cfg.get("bus", "SFX")).strip_edges()
    if AudioServer.get_bus_index(bus) == -1:
        return { "ok": false, "error": "Bus de audio inexistente: %s" % bus }

    var stream: AudioStream = null
    var stream_path := String(cfg.get("stream_path", "")).strip_edges()
    if stream_path != "":
        if not (stream_path.begins_with("res://") or stream_path.begins_with("user://")):
            return { "ok": false, "error": "Ruta de audio inválida: %s" % stream_path }
        if not ResourceLoader.exists(stream_path) and not FileAccess.file_exists(stream_path):
            return { "ok": false, "error": "El archivo de audio no existe: %s" % stream_path }
        stream = load(stream_path) as AudioStream
        if stream == null:
            return { "ok": false, "error": "El recurso no es AudioStream: %s" % stream_path }
    elif bool(cfg.get("synthetic_tone", false)):
        var gen := AudioStreamGenerator.new()
        gen.mix_rate = 22050.0
        gen.buffer_length = 0.2
        stream = gen

    var vol_db := clampf(float(cfg.get("volume_db", 0.0)), -80.0, 24.0)
    var autoplay_now := bool(cfg.get("autoplay_now", false))

    if dim == "2d":
        var existing2 := parent.get_node_or_null(NodePath(name_str)) as AudioStreamPlayer2D
        var p2 := existing2 if existing2 != null else AudioStreamPlayer2D.new()
        if existing2 == null:
            p2.name = name_str
            parent.add_child(p2)
        p2.bus = bus
        p2.volume_db = vol_db
        if cfg.has("max_distance"):
            p2.max_distance = maxf(1.0, float(cfg["max_distance"]))
        if pos is Vector2:
            p2.position = pos
        if stream != null:
            p2.stream = stream
        if autoplay_now and p2.stream != null:
            p2.play()
        return {
            "ok": true,
            "ruta": str(p2.get_path()),
            "dimension": "2d",
            "bus": String(p2.bus),
            "playing": p2.playing,
            "has_stream": p2.stream != null,
        }
    else:
        var existing3 := parent.get_node_or_null(NodePath(name_str)) as AudioStreamPlayer3D
        var p3 := existing3 if existing3 != null else AudioStreamPlayer3D.new()
        if existing3 == null:
            p3.name = name_str
            parent.add_child(p3)
        p3.bus = bus
        p3.volume_db = vol_db
        if cfg.has("max_distance"):
            p3.max_distance = maxf(0.0, float(cfg["max_distance"]))
        if pos is Vector3:
            p3.position = pos
        if stream != null:
            p3.stream = stream
        if autoplay_now and p3.stream != null:
            p3.play()
        return {
            "ok": true,
            "ruta": str(p3.get_path()),
            "dimension": "3d",
            "bus": String(p3.bus),
            "playing": p3.playing,
            "has_stream": p3.stream != null,
        }


static func attach_sfx_on_signal(emitter: Node, signal_name: String, cfg: Dictionary) -> Dictionary:
    if emitter == null:
        return { "ok": false, "error": "El nodo emisor no existe" }
    var sig := signal_name.strip_edges()
    if sig == "" or not emitter.has_signal(sig):
        return { "ok": false, "error": "La señal '%s' no existe en %s" % [sig, emitter.name] }

    var bus := String(cfg.get("bus", "SFX")).strip_edges()
    if AudioServer.get_bus_index(bus) == -1:
        return { "ok": false, "error": "Bus de audio inexistente: %s" % bus }

    var player_name := String(cfg.get("nombre", "Sfx_%s" % sig)).strip_edges()
    var dim := String(cfg.get("dimension", "global")).strip_edges().to_lower()
    var player: Node = emitter.get_node_or_null(NodePath(player_name))
    if player == null:
        match dim:
            "2d":
                player = AudioStreamPlayer2D.new()
            "3d":
                player = AudioStreamPlayer3D.new()
            _:
                player = AudioStreamPlayer.new()
        player.name = player_name
        emitter.add_child(player)

    player.set("bus", bus)
    player.set("volume_db", clampf(float(cfg.get("volume_db", 0.0)), -80.0, 24.0))

    var stream_path := String(cfg.get("stream_path", "")).strip_edges()
    if stream_path != "":
        if not ResourceLoader.exists(stream_path) and not FileAccess.file_exists(stream_path):
            return { "ok": false, "error": "Recurso de audio no existe: %s" % stream_path }
        var s := load(stream_path) as AudioStream
        if s == null:
            return { "ok": false, "error": "No es un AudioStream válido: %s" % stream_path }
        player.set("stream", s)
    elif bool(cfg.get("synthetic_tone", false)):
        var gen := AudioStreamGenerator.new()
        gen.mix_rate = 22050.0
        gen.buffer_length = 0.15
        player.set("stream", gen)

    var sig_args := _signal_arg_count(emitter, sig)
    var cb := Callable(player, "play")
    if sig_args > 0:
        cb = cb.unbind(sig_args)
    if not emitter.is_connected(sig, cb):
        var err := emitter.connect(sig, cb)
        if err != OK:
            return { "ok": false, "error": "Error conectando señal '%s': %s" % [sig, error_string(err)] }

    var connected := false
    for c in emitter.get_signal_connection_list(sig):
        var ccb: Callable = c.get("callable")
        if ccb.get_object() == player:
            connected = true
            break

    if not connected:
        return { "ok": false, "error": "verify falló: conexión SFX no visible en get_signal_connection_list" }

    return {
        "ok": true,
        "emisor": str(emitter.get_path()),
        "senal": sig,
        "player_path": str(player.get_path()),
        "dimension": dim,
        "bus": bus,
    }


static func _signal_arg_count(obj: Object, sig: String) -> int:
    for s in obj.get_signal_list():
        if String(s.get("name", "")) == sig:
            var args: Variant = s.get("args", [])
            return (args as Array).size() if args is Array else 0
    return 0
