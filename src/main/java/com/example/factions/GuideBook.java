package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.List;

/**
 * Внутриигровой гайдбук по FactionsMod (обычная написанная книга Minecraft).
 * Обновляется вместе с каждым обновлением мода!
 */
public final class GuideBook {
    public static final String GUIDE_VERSION = "1.4.0";

    private GuideBook() {}

    public static ItemStack create() {
        List<Filterable<Component>> pages = new ArrayList<>();

        pages.add(page(
                "§l§9FactionsMod v" + GUIDE_VERSION + "§r\n"
                + "§8Гайдбук сервера§r\n\n"
                + "В мире 3 фракции:\n"
                + "§3• Новизна§r (Mekanism, AE2, Superb Warfare)\n"
                + "§6• Стимпанк§r (Create и аддоны)\n"
                + "§5• Магия§r (Ars Nouveau, руны, заклинания)\n\n"
                + "Выбор фракции:\n"
                + "§l/faction choose <id>§r\n"
                + "В TAB и чате видно цвет фракции!"
        ));

        pages.add(page(
                "§l§2Города и земля§r\n\n"
                + "• Основать (на своей земле):\n  §l/city create <имя>§r\n"
                + "• Клейм (смежный чанк):\n  §l/city claim§r\n"
                + "• Автоклейм на ходу:\n  §l/city autoclaim§r\n"
                + "• Убрать чанк:\n  §l/city unclaim§r\n"
                + "• Карта 9×9:\n  §l/city map§r\n"
                + "• Границы частицами:\n  §l/city border§r\n"
                + "• Список: §l/city list§r"
        ));

        pages.add(page(
                "§l§3Люди, /trust и замы§r\n\n"
                + "• Приглашать можно из §lЛЮБОЙ§r фракции:\n  §l/city invite <ник>§r\n  §l/city join§r\n"
                + "• §lДоверенный без вступления:§r\n  §l/trust <ник>§r\n  §l/untrust <ник>§r\n  §l/city trusted§r\n"
                + "• Заместители мэра:\n  §l/city deputy add|remove|list§r\n"
                + "• Выход/кик/мэрия:\n  §l/city leave | kick | transfer§r"
        ));

        pages.add(page(
                "§l§6Флаги, MOTD и чаты§r\n\n"
                + "§l/city flag <флаг> <on|off>§r\n"
                + "• §lpvp§r — бои в городе\n"
                + "• §lguest_interact§r — двери/кнопки гостям\n"
                + "• §lexplosions§r — взрывы\n"
                + "• §lpublic_home§r — публичный варп\n"
                + "• §lmob_spawn§r — спавн мобов\n"
                + "• §lmob_grief§r — гриф мобами\n\n"
                + "Чаты: §l/fc§r (фракция), §l/cc§r (город)"
        ));

        pages.add(page(
                "§l§dДом, варпы и доска§r\n\n"
                + "• Точка дома города:\n  §l/city sethome§r\n  §l/city home§r\n"
                + "• Варп к другому городу (если public_home=on):\n  §l/city warp <город>§r\n"
                + "• Нельзя уйти в бою (combat tag)!\n"
                + "• Доска города:\n  §l/city motd <текст>§r\n  §l/city broadcast <текст>§r\n"
                + "• Переименовать:\n  §l/city rename <имя>§r"
        ));

        pages.add(page(
                "§l§1Дипломатия и лог§r\n\n"
                + "• Союзы (нет friendly-fire, метка A на карте):\n  §l/city ally <город>§r\n  §l/city unally <город>§r\n"
                + "• Враги (метка ! на карте):\n  §l/city enemy <город>§r\n  §l/city neutral <город>§r\n"
                + "• Статус:\n  §l/city diplomacy§r\n"
                + "• Журнал событий и вторжений:\n  §l/city log§r"
        ));

        pages.add(page(
                "§l§cОсады и Маяк§r\n\n"
                + "§lОсада: /city siege <город>§r\n"
                + "• Нужен статус enemy и защитники онлайн.\n"
                + "• 60 сек подготовка, 10 мин бой за §lспорный пограничный чанк§r.\n"
                + "• Блоки НЕ ломаются!\n"
                + "• Килы в точке дают ±10%.\n"
                + "• Победа: захват чанка + слава в §l/city top§r.\n\n"
                + "§lЗахват маяка§r идёт по таймеру — бафф фракции!"
        ));

        pages.add(page(
                "§l§5Топы и команды§r\n\n"
                + "• Стата фракций:\n  §l/faction stats§r\n"
                + "• Топ бойцов (PvP K/D):\n  §l/faction top§r\n"
                + "• Топ городов:\n  §l/city top§r\n"
                + "• Получить этот гайдбук:\n  §l/faction guide§r\n  (или §l/fguide§r)\n\n"
                + "§8Админка: spy, bypass, event start|stop, siege stop, admin info|delete|tp|export§r"
        ));

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        WrittenBookContent content = new WrittenBookContent(
                Filterable.passThrough("Гайд FactionsMod v" + GUIDE_VERSION),
                "FactionsMod",
                0,
                pages,
                true
        );
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, content);
        return book;
    }

    private static Filterable<Component> page(String text) {
        return Filterable.passThrough(Component.literal(text));
    }
}
