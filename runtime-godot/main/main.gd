extends Node3D
## Escena de arranque del runtime (esqueleto Fase 0).
## Muestra el estado del puente: conectado al plugin Kotlin (en el teléfono) o
## disponible vía dispatch_json (en CI headless). El núcleo de módulos llega en
## la Fase 1; esta escena solo prueba que el motor vive.

@onready var etiqueta: Label = $CapaUI/Estado

var _frames := 0


func _ready() -> void:
        # En Android el autoload conecta en el primer frame de _ready; dar margen
        # (120 frames ≈ 2 s) para no mostrar "modo headless (CI)" por timing.
        if OS.has_feature("android"):
                for _i in range(120):
                        if GodotBridge.esta_conectado_al_plugin():
                                break
                        await get_tree().process_frame
        var conectado := GodotBridge.esta_conectado_al_plugin()
        if conectado:
                etiqueta.text = "VertilRealms — motor vivo, puente conectado al plugin Kotlin"
        else:
                etiqueta.text = "VertilRealms — motor vivo, puente en modo headless (CI)"
        var respuesta := GodotBridge.dispatch_json("ping", "{}")
        var parsed = JSON.parse_string(respuesta)
        if parsed is Dictionary and parsed.get("ok", false):
                print("[runtime] ping del puente: ", parsed.get("evidencia", {}))
        else:
                printerr("[runtime] el ping del puente falló: ", respuesta)


func _process(_delta: float) -> void:
        _frames += 1
        if _frames == 60:
                var errores = JSON.parse_string(GodotBridge.dispatch_json("game_errors", "{}"))
                if errores is Dictionary and errores.get("total", 1) > 0:
                        printerr("[runtime] errores acumulados: ", errores.get("errores", []))
