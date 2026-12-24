package com.example.auth

import android.app.Activity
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
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit

@Composable
fun PhoneAuthGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val auth = remember {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
            FirebaseAuth.getInstance()
        }.getOrNull()
    }
    var signedIn by remember { mutableStateOf(auth?.currentUser != null) }
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember {
        mutableStateOf(
            if (auth == null) "إعداد Firebase غير مكتمل. أضف ملف google-services.json وفعّل Phone Authentication."
            else ""
        )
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
            Text("أدخل رقم هاتفك مع مفتاح الدولة لاستلام رمز تحقق عبر SMS.")
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("رقم الهاتف، مثال: +9677XXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                enabled = verificationId == null && !busy
            )
            if (verificationId != null) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("رمز التحقق") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val firebaseAuth = auth ?: return@Button
                    val host = activity ?: run {
                        message = "تعذر بدء شاشة التحقق."
                        return@Button
                    }
                    busy = true
                    message = ""
                    if (verificationId == null) {
                        if (!Regex("^\\+[1-9][0-9]{7,14}$").matches(phone.trim())) {
                            busy = false
                            message = "اكتب الرقم بالصيغة الدولية، مثل +9677XXXXXXXX."
                            return@Button
                        }
                        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                            override fun onVerificationCompleted(credential: com.google.firebase.auth.PhoneAuthCredential) {
                                firebaseAuth.signInWithCredential(credential)
                                    .addOnCompleteListener { task ->
                                        busy = false
                                        message = if (task.isSuccessful) "" else (task.exception?.localizedMessage ?: "فشل تسجيل الدخول.")
                                    }
                            }

                            override fun onVerificationFailed(exception: FirebaseException) {
                                busy = false
                                message = exception.localizedMessage ?: "تعذر إرسال رمز التحقق."
                            }

                            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                                verificationId = id
                                busy = false
                                message = "تم إرسال الرمز. أدخله لإكمال تسجيل الدخول."
                            }
                        }
                        val options = PhoneAuthOptions.newBuilder(firebaseAuth)
                            .setPhoneNumber(phone.trim())
                            .setTimeout(60L, TimeUnit.SECONDS)
                            .setActivity(host)
                            .setCallbacks(callbacks)
                            .build()
                        PhoneAuthProvider.verifyPhoneNumber(options)
                    } else {
                        val id = verificationId
                        if (id == null || code.length != 6) {
                            busy = false
                            message = "أدخل رمز التحقق المكوّن من 6 أرقام."
                        } else {
                            val credential = PhoneAuthProvider.getCredential(id, code)
                            firebaseAuth.signInWithCredential(credential).addOnCompleteListener { task ->
                                busy = false
                                if (!task.isSuccessful) {
                                    message = if (task.exception is FirebaseAuthInvalidCredentialsException) {
                                        "رمز التحقق غير صحيح أو انتهت صلاحيته."
                                    } else {
                                        task.exception?.localizedMessage ?: "فشل تسجيل الدخول."
                                    }
                                }
                            }
                        }
                    }
                },
                enabled = !busy && auth != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) CircularProgressIndicator()
                else Text(if (verificationId == null) "إرسال رمز التحقق" else "تحقق ودخول")
            }
            if (verificationId != null) {
                Button(
                    onClick = {
                        verificationId = null
                        code = ""
                        message = "أدخل الرقم لإرسال رمز جديد."
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تغيير رقم الهاتف") }
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(message, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
