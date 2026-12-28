package com.nurababy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import com.nurababy.app.data.AppDatabase
import com.nurababy.app.data.SleepRepository
import com.nurababy.app.ui.MainViewModel
import com.nurababy.app.ui.NuraBabyApp

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(SleepRepository(AppDatabase.get(applicationContext)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NuraBabyApp(viewModel)
        }
    }
}
