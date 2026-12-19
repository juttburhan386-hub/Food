package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.auth.GoogleAuthHelper
import com.example.data.FirestoreRepository
import com.example.data.PreferencesManager
import com.example.ui.navigation.RecipeBookRoot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val databaseId = getString(R.string.firestore_database_id)
        val firestore = runCatching {
            if (GoogleAuthHelper.isFirebaseAvailable(this)) {
                FirebaseFirestore.getInstance(databaseId)
            } else {
                null
            }
        }.getOrNull()
        val repository = FirestoreRepository(firestore)
        val preferencesManager = PreferencesManager(applicationContext)

        lifecycleScope.launch {
            GoogleAuthHelper.attemptAutoSignIn(this@MainActivity)
        }

        setContent {
            RecipeBookRoot(
                repository = repository,
                preferencesManager = preferencesManager
            )
        }
    }
}
