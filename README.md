# MobForge (Fabric, Minecraft 26.3)

Personaliza mobs al aparecer y crea items propios, todo con comandos.

## Compilar

**Opcion A, en tu PC:** instala el JDK 25, abre una terminal en esta carpeta y ejecuta
`gradlew.bat build` (Windows) o `./gradlew build` (Linux/macOS). La primera vez descarga Minecraft.

**Opcion B, sin instalar nada:** sube el contenido de la carpeta (incluida `.github`) a un repositorio
de GitHub, abre la pestana *Actions* y descarga el artefacto cuando termine.

El mod queda en `build/libs/mobforge-1.0.0.jar`.

## Instalar

Fabric Loader 0.20.1 o superior, y en `mods/`: Fabric API para 26.3 y `mobforge-1.0.0.jar`.
Sodium es opcional. En un servidor, MobForge solo hace falta en el servidor.

Los comandos requieren permisos de operador (en un solo jugador, activa los trucos).

## Ejemplo completo

```
/mf item create espada_rubi minecraft:diamond_sword
/mf item displayname espada_rubi &cEspada de Rubi
/mf item lore add espada_rubi &7Forjada en el Nether
/mf item attribute add espada_rubi minecraft:attack_damage 6 add_value mainhand
/mf item enchant espada_rubi minecraft:fire_aspect 2
/mf item durability espada_rubi 3000
/mf item give espada_rubi

/mf mob name minecraft:zombie &4Zombi Elite
/mf mob attribute set minecraft:zombie minecraft:max_health 60
/mf mob attribute set minecraft:zombie minecraft:movement_speed 0.3
/mf mob equip minecraft:zombie mainhand custom espada_rubi 0.25
/mf mob equip minecraft:zombie head item minecraft:iron_helmet
/mf mob effect add minecraft:zombie minecraft:fire_resistance -1 0 false
/mf mob chance minecraft:zombie 30

/summon minecraft:zombie
```

Para probar sin azar, deja `chance` en 100.

## Comandos de mobs (`/mf mob ...`)

| Comando | Que hace |
|---|---|
| `list`, `show <mob>`, `clear <mob>` | Ver o borrar reglas |
| `chance <mob> <0-100>` | Porcentaje de apariciones afectadas |
| `name <mob> <texto>` | Nombre (colores con `&`) |
| `flag <mob> <propiedad> <true/false>` | name_visible, silent, glowing, invulnerable, no_ai, no_gravity, can_pick_up_loot, persistent |
| `attribute set <mob> <atributo> <valor>` / `attribute remove` | Vida, dano, velocidad, escala (`minecraft:scale`), etc. |
| `equip <mob> <ranura> item <item> [0-1]` | Item vanilla; el numero es la probabilidad de soltarlo |
| `equip <mob> <ranura> custom <nombre> [0-1]` | Item personalizado |
| `unequip <mob> <ranura>` | mainhand, offhand, head, chest, legs, feet, body, saddle |
| `effect add <mob> <efecto> [segundos] [amplificador] [particulas]` | -1 o 0 segundos = infinito; amplificador 0 = nivel I |
| `effect remove <mob> <efecto>` | Quitar efecto |

## Comandos de items (`/mf item ...`)

| Comando | Que hace |
|---|---|
| `create <nombre> <item base>` | El nombre va sin espacios |
| `list`, `show`, `delete`, `give <nombre> [jugadores] [cantidad]` | Gestion |
| `displayname <nombre> <texto>` | Nombre visible |
| `lore add <nombre> <texto>` / `lore clear <nombre>` | Descripcion |
| `attribute add <nombre> <atributo> <cantidad> <operacion> <ranura>` | Dano, armadura (`minecraft:armor`), dureza, etc. |
| `attribute remove <nombre> <atributo>` | Quita ese atributo, tambien el de fabrica |
| `enchant <nombre> <encantamiento> <nivel>` | Nivel 0 lo quita |
| `durability`, `unbreakable`, `miningspeed` | Resistencia y velocidad de minado |
| `glint`, `rarity`, `color <hex>` | Apariencia (color: solo items tenibles, como el cuero) |
| `model <nombre> <id>` / `armortexture <nombre> <id>` | Modelos y texturas de un resource pack |
| `component set <nombre> <componente> <json>` / `component remove` | Cualquier otro componente vanilla |

Ejemplo avanzado (hacer comestible un palo):

```
/mf item create pan_magico minecraft:stick
/mf item component set pan_magico minecraft:food {"nutrition":8,"saturation":10,"can_always_eat":true}
/mf item component set pan_magico minecraft:consumable {}
```

## Cosas a saber

- Los cambios afectan a mobs que aparezcan despues, no a los que ya existen.
- Los animales generados junto con terreno nuevo pueden no recibir la regla.
- Un item personalizado se basa en un item vanilla; el mod no registra IDs nuevos.
  Los items ya entregados no cambian al editar la definicion.
- Algunos mobs no muestran armadura o no usan armas, y no admiten todos los atributos.
- La configuracion esta en `config/mobforge.json`; si la editas a mano, usa `/mf reload`.
