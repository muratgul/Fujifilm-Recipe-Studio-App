package com.xt5recipe.app

import android.app.Application
import com.xt5recipe.app.camera.CameraConnectionManager
import com.xt5recipe.app.data.local.AppDatabase
import com.xt5recipe.app.data.repository.RecipeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class XT5Application : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val recipeRepository: RecipeRepository by lazy {
        RecipeRepository(
            recipeDao = database.recipeDao(),
            backupDao = database.cameraBackupDao(),
            context = this
        )
    }

    val connectionManager: CameraConnectionManager by lazy {
        CameraConnectionManager(
            context = this,
            scope = appScope
        )
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch(Dispatchers.IO) {
            recipeRepository.seedStarterRecipesIfEmpty()
        }
    }
}
