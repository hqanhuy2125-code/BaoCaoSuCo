package com.example.baocaosuco.resident;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.baocaosuco.R;
import com.example.baocaosuco.data.model.User;
import com.example.baocaosuco.integration.ui.AccountScreen;
import com.example.baocaosuco.integration.ui.IncidentUiText;

/** Account screen for residents; shows and edits only what the backend supports. */
public class ResidentProfileActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_resident_profile);
        IncidentUiText.applyInsets(this, findViewById(R.id.main));
        AccountScreen.attach(this, User.ROLE_RESIDENT);
    }
}
