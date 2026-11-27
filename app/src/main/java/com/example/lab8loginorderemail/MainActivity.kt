
package com.example.lab8loginorderemail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

data class Food(
    val id: String,
    val name: String,
    val description: String,
    val price: Long
)

data class CartLine(
    val food: Food,
    val quantity: Int
)

private val foodMenu = listOf(
    Food("pho", "Phở bò", "Phở bò truyền thống", 45000),
    Food("rice", "Cơm gà", "Cơm gà thơm ngon", 40000),
    Food("burger", "Hamburger", "Burger bò phô mai", 35000),
    Food("noodle", "Mì xào", "Mì xào rau củ và thịt", 38000),
    Food("tea", "Trà chanh", "Trà chanh mát lạnh", 15000)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FoodOrderApp()
                }
            }
        }
    }
}

@Composable
fun FoodOrderApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }

    var isLoggedIn by remember {
        mutableStateOf(auth.currentUser != null)
    }
    var userEmail by remember {
        mutableStateOf(auth.currentUser?.email.orEmpty())
    }

    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }

    val cart = remember { mutableStateMapOf<String, CartLine>() }

    val total = cart.values.sumOf { line ->
        line.food.price * line.quantity
    }

    if (!isLoggedIn) {
        AuthScreen(
            isSignUp = isSignUp,
            email = email,
            password = password,
            message = message,
            isBusy = isBusy,
            onEmailChange = { email = it },
            onPasswordChange = { password = it },
            onToggleMode = {
                isSignUp = !isSignUp
                message = ""
            },
            onSubmit = {
                val cleanEmail = email.trim()

                if (!android.util.Patterns.EMAIL_ADDRESS
                        .matcher(cleanEmail).matches()
                ) {
                    message = "Vui lòng nhập email hợp lệ."
                } else if (password.length < 6) {
                    message = "Mật khẩu phải có ít nhất 6 ký tự."
                } else {
                    isBusy = true
                    message = "Đang xác thực tài khoản..."

                    val task = if (isSignUp) {
                        auth.createUserWithEmailAndPassword(
                            cleanEmail,
                            password
                        )
                    } else {
                        auth.signInWithEmailAndPassword(
                            cleanEmail,
                            password
                        )
                    }

                    task.addOnCompleteListener { result ->
                        isBusy = false

                        if (result.isSuccessful) {
                            userEmail =
                                auth.currentUser?.email.orEmpty()
                            isLoggedIn = auth.currentUser != null
                            message = ""
                            password = ""
                        } else {
                            message = result.exception?.localizedMessage
                                ?: "Xác thực thất bại."
                        }
                    }
                }
            }
        )
    } else {
        FoodMenuScreen(
            userEmail = userEmail,
            cart = cart,
            total = total,
            customerName = customerName,
            address = address,
            message = message,
            isBusy = isBusy,
            onNameChange = { customerName = it },
            onAddressChange = { address = it },
            onAdd = { food ->
                val old = cart[food.id]
                cart[food.id] = CartLine(
                    food = food,
                    quantity = (old?.quantity ?: 0) + 1
                )
                message = ""
            },
            onDecrease = { id ->
                val old = cart[id]

                if (old != null) {
                    if (old.quantity <= 1) {
                        cart.remove(id)
                    } else {
                        cart[id] = old.copy(
                            quantity = old.quantity - 1
                        )
                    }
                }
                message = ""
            },
            onPlaceOrder = {
                val user = auth.currentUser

                if (user == null) {
                    isLoggedIn = false
                    userEmail = ""
                    message = "Vui lòng đăng nhập lại."
                } else if (cart.isEmpty()) {
                    message = "Bạn chưa chọn món ăn."
                } else if (
                    customerName.isBlank() || address.isBlank()
                ) {
                    message = "Vui lòng nhập tên và địa chỉ giao hàng."
                } else {
                    isBusy = true
                    message = "Đang xác thực tài khoản..."

                    // Yêu cầu Firebase làm mới ID token.
                    user.getIdToken(true)
                        .addOnSuccessListener {
                            val currentUser = auth.currentUser

                            if (
                                currentUser == null ||
                                currentUser.uid != user.uid
                            ) {
                                isBusy = false
                                isLoggedIn = false
                                userEmail = ""
                                message =
                                    "Phiên đăng nhập không hợp lệ."
                                return@addOnSuccessListener
                            }

                            val orderItems = cart.values.map { line ->
                                hashMapOf(
                                    "foodId" to line.food.id,
                                    "name" to line.food.name,
                                    "price" to line.food.price,
                                    "quantity" to line.quantity,
                                    "subtotal" to (
                                        line.food.price * line.quantity
                                    )
                                )
                            }

                            val order = hashMapOf<String, Any>(
                                "userId" to currentUser.uid,
                                "email" to (currentUser.email ?: ""),
                                "customerName" to customerName.trim(),
                                "address" to address.trim(),
                                "items" to orderItems,
                                "total" to total,
                                "status" to "pending",
                                "createdAt" to
                                    FieldValue.serverTimestamp()
                            )

                            db.collection("orders")
                                .add(order)
                                .addOnSuccessListener { document ->
                                    isBusy = false
                                    cart.clear()
                                    message =
                                        "Đặt hàng thành công!\n" +
                                        "Mã đơn: ${document.id}"
                                }
                                .addOnFailureListener { error ->
                                    isBusy = false
                                    message =
                                        "Lưu đơn thất bại: " +
                                        (error.localizedMessage
                                            ?: "Lỗi không xác định")
                                }
                        }
                        .addOnFailureListener { error ->
                            isBusy = false
                            message =
                                "Không thể xác thực tài khoản. " +
                                (error.localizedMessage ?: "")
                        }
                }
            },
            onSignOut = {
                auth.signOut()
                isLoggedIn = false
                userEmail = ""
                cart.clear()
                email = ""
                password = ""
                message = ""
            }
        )
    }
}

@Composable
fun AuthScreen(
    isSignUp: Boolean,
    email: String,
    password: String,
    message: String,
    isBusy: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleMode: () -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "FOOD ORDER",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isSignUp) "Tạo tài khoản mới" else "Đăng nhập"
        )

        Spacer(modifier = Modifier.height(20.dp))

        OutlinedTextField(
            value = email,
            onValueChange = onEmailChange,
            label = { Text("Email") },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            label = { Text("Mật khẩu (ít nhất 6 ký tự)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onSubmit,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    isBusy -> "Đang xử lý..."
                    isSignUp -> "Đăng ký"
                    else -> "Đăng nhập"
                }
            )
        }

        TextButton(
            onClick = onToggleMode,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (isSignUp) {
                    "Đã có tài khoản? Đăng nhập"
                } else {
                    "Chưa có tài khoản? Đăng ký"
                }
            )
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun FoodMenuScreen(
    userEmail: String,
    cart: Map<String, CartLine>,
    total: Long,
    customerName: String,
    address: String,
    message: String,
    isBusy: Boolean,
    onNameChange: (String) -> Unit,
    onAddressChange: (String) -> Unit,
    onAdd: (Food) -> Unit,
    onDecrease: (String) -> Unit,
    onPlaceOrder: () -> Unit,
    onSignOut: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "ĐẶT ĐỒ ĂN",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(text = "Tài khoản: $userEmail")

            TextButton(
                onClick = onSignOut,
                enabled = !isBusy
            ) {
                Text("Đăng xuất")
            }

            Divider()

            Text(
                text = "THỰC ĐƠN",
                style = MaterialTheme.typography.titleLarge
            )
        }

        items(
            items = foodMenu,
            key = { food -> "menu_${food.id}" }
        ) { food ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = food.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(text = food.description)
                    Text(text = "Giá: ${formatVnd(food.price)}")

                    Button(
                        onClick = { onAdd(food) },
                        enabled = !isBusy
                    ) {
                        Text("Thêm vào giỏ")
                    }
                }
            }
        }

        item {
            Divider()

            Text(
                text = "GIỎ HÀNG",
                style = MaterialTheme.typography.titleLarge
            )
        }

        items(
            items = cart.values.toList(),
            key = { line -> "cart_${line.food.id}" }
        ) { line ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = line.food.name)
                    Text(
                        text = "${line.quantity} x " +
                            formatVnd(line.food.price)
                    )
                }

                TextButton(
                    onClick = { onDecrease(line.food.id) },
                    enabled = !isBusy
                ) {
                    Text("−")
                }

                TextButton(
                    onClick = { onAdd(line.food) },
                    enabled = !isBusy
                ) {
                    Text("+")
                }
            }
        }

        item {
            Text(
                text = "Tổng tiền: ${formatVnd(total)}",
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = customerName,
                onValueChange = onNameChange,
                label = { Text("Tên người nhận") },
                singleLine = true,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = address,
                onValueChange = onAddressChange,
                label = { Text("Địa chỉ giao hàng") },
                minLines = 2,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onPlaceOrder,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isBusy) "Đang xử lý..."
                    else "ĐẶT HÀNG"
                )
            }

            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = message)
            }
        }
    }
}

fun formatVnd(amount: Long): String {
    return "%,d đ".format(amount).replace(',', '.')
}