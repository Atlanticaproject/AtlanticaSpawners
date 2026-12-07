package ru.atlantica.spawners.core;

import org.bukkit.entity.EntityType;

import java.util.EnumMap;
import java.util.Map;

/**
 * Russian display names for spawnable mobs. The map covers every living mob in
 * the current API so a spawner created by another plugin still gets a readable
 * contract name instead of a raw enum constant.
 */
public final class EntityNames {

    private static final Map<EntityType, String> NAMES = new EnumMap<>(EntityType.class);

    static {
        NAMES.put(EntityType.ALLAY, "Оллей");
        NAMES.put(EntityType.ARMADILLO, "Броненосец");
        NAMES.put(EntityType.ARMOR_STAND, "Стойка для брони");
        NAMES.put(EntityType.AXOLOTL, "Аксолотль");
        NAMES.put(EntityType.BAT, "Летучая мышь");
        NAMES.put(EntityType.BEE, "Пчела");
        NAMES.put(EntityType.BLAZE, "Всполох");
        NAMES.put(EntityType.BOGGED, "Болотный скелет");
        NAMES.put(EntityType.BREEZE, "Бриз");
        NAMES.put(EntityType.CAMEL, "Верблюд");
        NAMES.put(EntityType.CAMEL_HUSK, "Верблюд-кадавр");
        NAMES.put(EntityType.CAT, "Кошка");
        NAMES.put(EntityType.CAVE_SPIDER, "Пещерный паук");
        NAMES.put(EntityType.CHICKEN, "Курица");
        NAMES.put(EntityType.COD, "Треска");
        NAMES.put(EntityType.COPPER_GOLEM, "Медный голем");
        NAMES.put(EntityType.COW, "Корова");
        NAMES.put(EntityType.CREAKING, "Скрипун");
        NAMES.put(EntityType.CREEPER, "Крипер");
        NAMES.put(EntityType.DOLPHIN, "Дельфин");
        NAMES.put(EntityType.DONKEY, "Осёл");
        NAMES.put(EntityType.DROWNED, "Утопленник");
        NAMES.put(EntityType.ELDER_GUARDIAN, "Древний страж");
        NAMES.put(EntityType.ENDER_DRAGON, "Дракон Края");
        NAMES.put(EntityType.ENDERMAN, "Эндермен");
        NAMES.put(EntityType.ENDERMITE, "Чешуйница Края");
        NAMES.put(EntityType.EVOKER, "Вызыватель");
        NAMES.put(EntityType.FOX, "Лиса");
        NAMES.put(EntityType.FROG, "Лягушка");
        NAMES.put(EntityType.GHAST, "Гаст");
        NAMES.put(EntityType.GIANT, "Гигант");
        NAMES.put(EntityType.GLOW_SQUID, "Светящийся спрут");
        NAMES.put(EntityType.GOAT, "Коза");
        NAMES.put(EntityType.GUARDIAN, "Страж");
        NAMES.put(EntityType.HAPPY_GHAST, "Счастливый гаст");
        NAMES.put(EntityType.HOGLIN, "Хоглин");
        NAMES.put(EntityType.HORSE, "Лошадь");
        NAMES.put(EntityType.HUSK, "Кадавр");
        NAMES.put(EntityType.ILLUSIONER, "Иллюзионист");
        NAMES.put(EntityType.IRON_GOLEM, "Железный голем");
        NAMES.put(EntityType.LLAMA, "Лама");
        NAMES.put(EntityType.MAGMA_CUBE, "Магмовый куб");
        NAMES.put(EntityType.MANNEQUIN, "Манекен");
        NAMES.put(EntityType.MOOSHROOM, "Грибная корова");
        NAMES.put(EntityType.MULE, "Мул");
        NAMES.put(EntityType.NAUTILUS, "Наутилус");
        NAMES.put(EntityType.OCELOT, "Оцелот");
        NAMES.put(EntityType.PANDA, "Панда");
        NAMES.put(EntityType.PARCHED, "Выжженный");
        NAMES.put(EntityType.PARROT, "Попугай");
        NAMES.put(EntityType.PHANTOM, "Фантом");
        NAMES.put(EntityType.PIG, "Свинья");
        NAMES.put(EntityType.PIGLIN, "Пиглин");
        NAMES.put(EntityType.PIGLIN_BRUTE, "Свирепый пиглин");
        NAMES.put(EntityType.PILLAGER, "Разбойник");
        NAMES.put(EntityType.POLAR_BEAR, "Белый медведь");
        NAMES.put(EntityType.PUFFERFISH, "Иглобрюх");
        NAMES.put(EntityType.RABBIT, "Кролик");
        NAMES.put(EntityType.RAVAGER, "Разоритель");
        NAMES.put(EntityType.SALMON, "Лосось");
        NAMES.put(EntityType.SHEEP, "Овца");
        NAMES.put(EntityType.SHULKER, "Шалкер");
        NAMES.put(EntityType.SILVERFISH, "Чешуйница");
        NAMES.put(EntityType.SKELETON, "Скелет");
        NAMES.put(EntityType.SKELETON_HORSE, "Лошадь-скелет");
        NAMES.put(EntityType.SLIME, "Слизень");
        NAMES.put(EntityType.SNIFFER, "Нюхач");
        NAMES.put(EntityType.SNOW_GOLEM, "Снежный голем");
        NAMES.put(EntityType.SPIDER, "Паук");
        NAMES.put(EntityType.SQUID, "Спрут");
        NAMES.put(EntityType.STRAY, "Зимогор");
        NAMES.put(EntityType.STRIDER, "Страйдер");
        NAMES.put(EntityType.SULFUR_CUBE, "Серный куб");
        NAMES.put(EntityType.TADPOLE, "Головастик");
        NAMES.put(EntityType.TRADER_LLAMA, "Лама торговца");
        NAMES.put(EntityType.TROPICAL_FISH, "Тропическая рыба");
        NAMES.put(EntityType.TURTLE, "Черепаха");
        NAMES.put(EntityType.VEX, "Векс");
        NAMES.put(EntityType.VILLAGER, "Житель");
        NAMES.put(EntityType.VINDICATOR, "Поборник");
        NAMES.put(EntityType.WANDERING_TRADER, "Странствующий торговец");
        NAMES.put(EntityType.WARDEN, "Хранитель");
        NAMES.put(EntityType.WITCH, "Ведьма");
        NAMES.put(EntityType.WITHER, "Иссушитель");
        NAMES.put(EntityType.WITHER_SKELETON, "Скелет-иссушитель");
        NAMES.put(EntityType.WOLF, "Волк");
        NAMES.put(EntityType.ZOGLIN, "Зоглин");
        NAMES.put(EntityType.ZOMBIE, "Зомби");
        NAMES.put(EntityType.ZOMBIE_HORSE, "Зомби-лошадь");
        NAMES.put(EntityType.ZOMBIE_NAUTILUS, "Зомби-наутилус");
        NAMES.put(EntityType.ZOMBIE_VILLAGER, "Зомби-житель");
        NAMES.put(EntityType.ZOMBIFIED_PIGLIN, "Зомбифицированный пиглин");
    }

    private EntityNames() {
    }

    public static String russian(EntityType type) {
        if (type == null) {
            return "Неизвестно";
        }
        String name = NAMES.get(type);
        return name != null ? name : humanize(type);
    }

    private static String humanize(EntityType type) {
        String key = type.getKey().getKey().replace('_', ' ');
        if (key.isEmpty()) {
            return type.name();
        }
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }
}
