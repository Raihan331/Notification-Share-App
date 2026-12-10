<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#F4F6F9"
    android:padding="16dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">

        <!-- হেডার -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:background="#1A237E"
            android:orientation="vertical"
            android:padding="18dp"
            android:layout_marginBottom="16dp">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="PEERLESS Notif Share"
                android:textColor="#FFFFFF"
                android:textSize="22sp"
                android:textStyle="bold" />

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="Live Device Notification Bridge • Rayhan Mustakim"
                android:textColor="#C5CAE9"
                android:textSize="13sp"
                android:layout_marginTop="4dp" />
        </LinearLayout>

        <!-- দুইটি মূল মোড বাটন -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="horizontal"
            android:weightSum="2"
            android:layout_marginBottom="16dp">

            <Button
                android:id="@+id/btnModeShare"
                android:layout_width="0dp"
                android:layout_height="55dp"
                android:layout_weight="1"
                android:text="📤 Share করুন"
                android:textStyle="bold"
                android:backgroundTint="#0288D1"
                android:textColor="#FFFFFF"
                android:layout_marginEnd="6dp" />

            <Button
                android:id="@+id/btnModeReceive"
                android:layout_width="0dp"
                android:layout_height="55dp"
                android:layout_weight="1"
                android:text="📥 Receive করুন"
                android:textStyle="bold"
                android:backgroundTint="#2E7D32"
                android:textColor="#FFFFFF"
                android:layout_marginStart="6dp" />
        </LinearLayout>

        <!-- SHARE প্যানেল -->
        <LinearLayout
            android:id="@+id/layoutShare"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:background="#FFFFFF"
            android:padding="16dp"
            android:visibility="visible">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="অন্য ডিভাইসে নোটিফিকেশন পাঠান"
                android:textSize="17sp"
                android:textStyle="bold"
                android:textColor="#0288D1"
                android:layout_marginBottom="8dp" />

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="রিসিভার ফোনের গোপন কোডটি নিচে লিখে কানেক্ট করুন:"
                android:textSize="14sp"
                android:layout_marginBottom="10dp" />

            <EditText
                android:id="@+id/etSecretCode"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:hint="গোপন কোড দিন (যেমন: 482910)"
                android:inputType="number"
                android:maxLength="6"
                android:textSize="18sp"
                android:padding="12dp"
                android:background="@android:drawable/edit_text"
                android:layout_marginBottom="12dp" />

            <Button
                android:id="@+id/btnStartShare"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Connect &amp; Start Sharing"
                android:backgroundTint="#0288D1"
                android:textColor="#FFFFFF" />

            <Button
                android:id="@+id/btnStopShare"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Stop Sharing"
                android:backgroundTint="#D32F2F"
                android:textColor="#FFFFFF"
                android:visibility="gone"
                android:layout_marginTop="8dp" />
        </LinearLayout>

        <!-- RECEIVE প্যানেল -->
        <LinearLayout
            android:id="@+id/layoutReceive"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:background="#FFFFFF"
            android:padding="16dp"
            android:visibility="gone">

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="নোটিফিকেশন রিসিভ মোড"
                android:textSize="17sp"
                android:textStyle="bold"
                android:textColor="#2E7D32"
                android:layout_marginBottom="8dp" />

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="আপনার গোপন কানেকশন কোড (অন্য ফোনে এই কোডটি দিন):"
                android:textSize="14sp" />

            <TextView
                android:id="@+id/tvGeneratedCode"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="------"
                android:textSize="32sp"
                android:textStyle="bold"
                android:gravity="center"
                android:textColor="#1A237E"
                android:background="#E8EAF6"
                android:padding="14dp"
                android:layout_marginTop="10dp"
                android:layout_marginBottom="10dp" />

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="horizontal"
                android:weightSum="2">

                <Button
                    android:id="@+id/btnNewCode"
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:text="🔄 নতুন কোড"
                    android:textSize="13sp"
                    android:backgroundTint="#455A64"
                    android:textColor="#FFFFFF"
                    android:layout_marginEnd="4dp" />

                <Button
                    android:id="@+id/btnManageBlocked"
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:text="🚫 অ্যাপ ব্লক লিস্ট"
                    android:textSize="13sp"
                    android:backgroundTint="#E65100"
                    android:textColor="#FFFFFF"
                    android:layout_marginStart="4dp" />
            </LinearLayout>

            <Button
                android:id="@+id/btnStopReceive"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:text="Stop Receiving"
                android:backgroundTint="#D32F2F"
                android:textColor="#FFFFFF"
