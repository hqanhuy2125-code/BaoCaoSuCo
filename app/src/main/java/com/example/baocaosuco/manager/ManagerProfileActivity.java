package com.example.baocaosuco.manager;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.model.User;
import com.example.baocaosuco.integration.ui.AccountScreen;
import com.example.baocaosuco.integration.ui.IncidentUiText;

/** Account screen for managers; shows and edits only what the backend supports. */
public class ManagerProfileActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manager_profile);
        IncidentUiText.applyInsets(this, findViewById(R.id.main));
        AccountScreen.attach(this, User.ROLE_MANAGER);
        // Back to ManagerMainActivity, which shows the shared incident list.
        findViewById(R.id.card_incident_management).setOnClickListener(v -> finish());
    }
}
