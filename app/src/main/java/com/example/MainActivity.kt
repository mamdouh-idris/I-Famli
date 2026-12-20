package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.auth.AuthScreen
import com.example.auth.RoleSelectionScreen
import com.example.auth.signOut
import com.example.data.FamilyRepository
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.userFacingFirestoreError
import com.example.ui.child.ChildModeHost
import com.example.ui.parent.ParentDashboardHost
import com.example.ui.theme.FamilyGuardTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FamilyGuardTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            val repository = remember(context.applicationContext) {
                FamilyRepository(context.applicationContext)
            }
            var profileLoaded by remember { mutableStateOf(false) }
            var userProfile by remember { mutableStateOf<UserProfile?>(null) }
            var isSavingRole by remember { mutableStateOf(false) }
            var roleError by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(user.uid) {
                repository.observeProfile(user.uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        roleError = userFacingFirestoreError(firestoreError ?: error)
                        profileLoaded = true
                    }
                    .collect { profile ->
                        userProfile = profile
                        profileLoaded = true
                    }
            }

            val handleSignOut: () -> Unit = {
                signOut(credentialManager = credentialManager, scope = scope)
            }

            when {
                !profileLoaded -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                userProfile == null -> {
                    RoleSelectionScreen(
                        initialDisplayName = user.displayName.orEmpty(),
                        isSaving = isSavingRole,
                        errorMessage = roleError,
                        onConfirm = { name, role ->
                            scope.launch {
                                isSavingRole = true
                                roleError = null
                                repository.saveProfile(name, role)
                                    .onFailure { roleError = userFacingFirestoreError(it) }
                                isSavingRole = false
                            }
                        },
                    )
                }

                userProfile!!.parsedRole == UserRole.PARENT -> {
                    ParentDashboardHost(
                        currentUserId = user.uid,
                        displayName = userProfile!!.displayName,
                        repository = repository,
                        onSignOut = handleSignOut,
                    )
                }

                else -> {
                    ChildModeHost(
                        currentUserId = user.uid,
                        repository = repository,
                        onSignOut = handleSignOut,
                    )
                }
            }
        }
    }
}
