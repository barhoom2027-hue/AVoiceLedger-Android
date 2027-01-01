package com.example.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth

@Composable
fun EmailAuthGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val auth = remember {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
            FirebaseAuth.getInstance()
        }.getOrNull()
    }
    var signedIn by remember { mutableStateOf(auth?.currentUser != null) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var createAccount by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember {
        mutableStateOf(if (auth == null) "تعذر تهيئة Firebase. تحقق من ملف الإعدادات." else "")
    }

    DisposableEffect(auth) {
        if (auth == null) return@DisposableEffect onDispose { }
        val listener = FirebaseAuth.AuthStateListener { signedIn = it.currentUser != null }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    if (signedIn) {
        content()
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("تسجيل الدخول", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(if (createAccount) "إنشاء حساب جديد بالبريد الإلكتروني" else "سجّل الدخول للمتابعة. ستبقى الجلسة محفوظة على هذا الجهاز.")
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("البريد الإلكتروني") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                enabled = !busy
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("كلمة المرور") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                enabled = !busy
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val firebaseAuth = auth ?: return@Button
                    if (email.isBlank() || !email.contains("@") || password.length < 6) {
                        message = "أدخل بريداً إلكترونياً صحيحاً وكلمة مرور من 6 أحرف على الأقل."
                        return@Button
                    }
                    busy = true
                    message = ""
                    val task = if (createAccount) {
                        firebaseAuth.createUserWithEmailAndPassword(email, password)
                    } else {
                        firebaseAuth.signInWithEmailAndPassword(email, password)
                    }
                    task.addOnCompleteListener { result ->
                        busy = false
                        if (result.isSuccessful && createAccount) {
                            result.result?.user?.sendEmailVerification()
                        }
                        if (!result.isSuccessful) {
                            message = when (result.exception) {
                                is com.google.firebase.auth.FirebaseAuthUserCollisionException -> "هذا البريد مسجل مسبقاً. اختر تسجيل الدخول."
                                is com.google.firebase.auth.FirebaseAuthInvalidUserException -> "لا يوجد حساب بهذا البريد."
                                is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException -> "البريد أو كلمة المرور غير صحيحة."
                                else -> result.exception?.localizedMessage ?: "تعذر إكمال العملية. تحقق من اتصال الإنترنت وإعداد Firebase."
                            }
                        }
                    }
                },
                enabled = !busy && auth != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) CircularProgressIndicator()
                else Text(if (createAccount) "إنشاء الحساب" else "دخول")
            }
            Button(
                onClick = {
                    createAccount = !createAccount
                    message = ""
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (createAccount) "لدي حساب بالفعل" else "إنشاء حساب جديد") }
            if (!createAccount) {
                Button(
                    onClick = {
                        val firebaseAuth = auth ?: return@Button
                        if (email.isBlank() || !email.contains("@")) {
                            message = "أدخل بريدك الإلكتروني أولاً لإرسال رابط إعادة تعيين كلمة المرور."
                        } else {
                            busy = true
                            firebaseAuth.sendPasswordResetEmail(email).addOnCompleteListener { result ->
                                busy = false
                                message = if (result.isSuccessful) "إذا كان البريد مسجلاً، فسيصلك رابط إعادة تعيين كلمة المرور."
                                else result.exception?.localizedMessage ?: "تعذر إرسال رابط إعادة التعيين."
                            }
                        }
                    },
                    enabled = !busy && auth != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("نسيت كلمة المرور؟") }
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(message, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
