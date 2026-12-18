package com.example.simbasapp.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simbasapp.data.Result
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.model.UserModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class LoginViewModel(private val repository: SimbasRepository) : ViewModel() {

    private val _loginState = MutableStateFlow<Result<UserModel>?>(null)
    val loginState: StateFlow<Result<UserModel>?> = _loginState

    fun login(email: String, password: String) {
        viewModelScope.launch {
            repository.login(email, password).collect { result ->
                _loginState.value = result
            }
        }
    }
}