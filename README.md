# AtlanticaSpawners

Спавнеры на Paper 26.3, которые можно ломать и ставить обратно с сохранением типа моба.
Доступ к поломке открывает личный контракт: три задания на тип спавнера, прогресс
хранится отдельно для каждого игрока.

- Paper / Leaf 26.3, Java 25
- Версия 1.0.0
- Зависимостей нет

## Что делает

- Спавнер дропает предмет-спавнер со своим типом моба (тип хранится в PDC предмета).
- Поставленный предмет создаёт спавнер того же типа.
- Пока контракт не выполнен, спавнер нельзя сломать: удар отменяется и показывает прогресс.
- ПКМ пустой рукой по спавнеру открывает меню контракта.
- В контракте три задания: убить мобов, сдать их дроп, добыть блок.
- После выполнения всех заданий спавнер разблокируется для этого игрока.
- Взрывы и поршни не трогают спавнеры.
- Прогресс сохраняется в `contracts.yml` и переживает рестарт.

## Команды

| Команда | Что делает |
|---|---|
| `/spawners help` | Список команд |
| `/spawners contract` | Открыть контракт на спавнере, на который смотрите |
| `/spawners info` | Прогресс по спавнеру или версия плагина |
| `/spawners list` | Все настроенные контракты |
| `/spawners give <игрок> <тип> [1-64]` | Выдать предмет-спавнер |
| `/spawners set <тип>` | Сменить тип спавнера, на который смотрите |
| `/spawners reset <игрок> [тип\|all]` | Сбросить прогресс |
| `/spawners reload` | Перечитать `config.yml` и `messages.yml` |

Alias: `/aspawner`.

## Права

| Право | По умолчанию | Назначение |
|---|---|---|
| `atlantica.spawners.use` | всем | Базовые команды |
| `atlantica.spawners.break` | всем | Ломать спавнеры после контракта |
| `atlantica.spawners.contract` | всем | Открывать контракты |
| `atlantica.spawners.bypass` | оператор | Ломать без контракта и права `break` |
| `atlantica.spawners.admin` | оператор | `give`, `set`, `reset`, `reload` |

## Настройка

`config.yml`:

```yaml
settings:
  require-permission: true
  require-silk-touch: false
  explosion-proof: true
  piston-proof: true
  open-contract-on-right-click: true
  click-cooldown-ms: 250
  drop-experience: 0
  disabled-worlds: []
  save-interval-seconds: 300

contracts:
  enabled: true
  require-completion: true
  types:
    ZOMBIE:
      display: "<green>Зомби"
      kill: 20
      collect: 16
      collect-material: ROTTEN_FLESH
      mine: 32
      mine-material: GRAVEL
      reward-commands:
        - "xp add {player} 10 levels"
```

Чтобы спавнеры ломались без заданий, поставьте `contracts.require-completion: false`.
Чтобы отключить контракты полностью, поставьте `contracts.enabled: false`.

Новый тип добавляется ключом `EntityType` в `contracts.types`. Материалы заданий —
имена `Material` из Paper. Неизвестные значения пишутся в лог и пропускаются.

## Сборка

```
mvn -B package
```

Готовый jar: `target/AtlanticaSpawners-1.0.0.jar`.
