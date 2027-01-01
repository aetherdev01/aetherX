package com.aether.x.core.apps

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/** Ciri game yang bisa dibaca dari APK dan namanya, tanpa daftar package. */
internal object GameSignals {

    private val engineLibraries = listOf(
        "libunity.so", "libil2cpp.so", "libue4.so", "libunreal.so", "libgodot_android.so",
        "libcocos", "libgdx.so", "libyoyo.so", "libcorona.so", "libsolar2d", "libdefold",
        "liblove.so", "libgame.so", "libminecraftpe.so", "libcryengine",
    )

    private val engineAssets = listOf(
        "assets/bin/data/globalgamemanagers", "assets/bin/data/data.unity3d", "assets/bin/data/maindata",
        "assets/game.droid", "assets/project.binary", "assets/_cl_", "assets/game.projectc",
        "assets/game.love", "assets/game.arcd", "assets/x-renpy/", "assets/ue4commandline.txt",
    )

    // Game HTML5 ringan (Construct, Phaser, RPG Maker, Cocos Creator, GDevelop).
    private val webEngineFiles = listOf(
        "c3runtime.js", "c2runtime.js", "phaser.js", "phaser.min.js", "rpg_core.js", "rmmz_core.js",
        "cocos2d-jsb.js", "cocos2d-js-min.js", "runtimegame.js", "playcanvas-stable.min.js",
    )

    private val engineActivities = listOf(
        "com.unity3d.player.", "com.epicgames.", "org.cocos2dx.", "com.cocos.", "org.godotengine.",
        "com.badlogic.gdx.", "com.yoyogames.", "com.dynamo.android.", "com.ansca.corona.",
        "org.love2d.", "org.renpy.", "com.google.androidgamesdk.",
    )

    private val gameMetaData = listOf("com.google.android.gms.games.app_id", "android.game_mode_config")

    private val genericWords = setOf("game", "games", "gim")
    private val genreWords = setOf(
        "arcade", "puzzle", "puzzles", "ludo", "chess", "catur", "domino",
        "poker", "bingo", "rpg", "mmorpg", "moba", "platformer", "roguelike", "congklak",
        "checkers", "halma", "billiards", "2048", "tictactoe",
    )
    private val genreFragments = listOf(
        "sudoku", "solitaire", "minesweeper", "mahjong", "tetris", "crossword", "tekateki", "blockpuzzle",
    )

    // Alat bantu game. Hanya membatalkan kata umum "game", bukan genre atau bukti engine.
    private val toolWords = setOf(
        "launcher", "booster", "boost", "turbo", "tuner", "tool", "tools", "toolkit", "toolbox", "mode", "space",
        "center", "centre", "hub", "store", "shop", "vpn", "guide", "panduan", "news", "recorder", "controller",
        "gamepad", "keyboard", "keymapper", "cheat", "cheats", "optimizer", "gfx", "fps", "assistant", "plugin",
        "plugins", "plus", "service", "services", "manager", "monitor", "overlay", "wallpaper", "wallpapers",
        "crosshair", "sensitivity", "topup", "tweak", "tweaks", "profile", "community", "chat", "stream",
    )
    private val toolFragments = listOf("gametool", "gamebooster", "gameturbo", "gamelauncher", "gamespace", "gamecenter", "gamehub", "gamehome")

    fun isGameLibraryOrAsset(entryName: String): Boolean {
        val name = entryName.lowercase(Locale.ROOT)
        val file = name.substringAfterLast('/')
        return when {
            file.endsWith(".so") -> engineLibraries.any(file::startsWith)
            name.startsWith("assets/") -> engineAssets.any(name::startsWith) || file in webEngineFiles
            else -> false
        }
    }

    fun isGameActivity(className: String): Boolean = engineActivities.any(className::startsWith)

    fun isGameMetaData(key: String): Boolean = key.lowercase(Locale.ROOT) in gameMetaData

    fun isGameTool(packageName: String, label: String): Boolean {
        val words = words(packageName) + words(label)
        return words.any { word -> word in toolWords || toolFragments.any(word::contains) }
    }

    fun nameLooksLikeGame(packageName: String, label: String): Boolean {
        val words = words(packageName) + words(label)
        if (words.any { word -> word in genreWords || genreFragments.any(word::contains) }) return true
        return words.any(genericWords::contains) && !isGameTool(packageName, label)
    }

    /** Hanya membaca daftar isi APK; tidak ada yang diekstrak. */
    fun apkLooksLikeGame(apk: File): Boolean = runCatching {
        ZipFile(apk).use { zip -> zip.entries().asSequence().any { isGameLibraryOrAsset(it.name) } }
    }.getOrDefault(false)

    private fun words(text: String): List<String> =
        text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
}
