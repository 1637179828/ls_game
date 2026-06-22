package com.luo163.ls_game.data

import android.content.Context
import com.luo163.ls_game.model.PlayerGender
import com.luo163.ls_game.model.PlayerProfile

class PlayerProfileStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(profile: PlayerProfile) {
        prefs.edit()
            .putString(KEY_NAME, profile.name)
            .putString(KEY_GENDER, profile.gender.name)
            .apply()
    }

    fun load(): PlayerProfile? {
        val name = prefs.getString(KEY_NAME, null) ?: return null
        val genderName = prefs.getString(KEY_GENDER, null) ?: return null
        val gender = runCatching { PlayerGender.valueOf(genderName) }.getOrNull() ?: return null
        return PlayerProfile(name = name, gender = gender)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "player_profile"
        private const val KEY_NAME = "name"
        private const val KEY_GENDER = "gender"
    }
}
