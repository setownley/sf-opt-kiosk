package com.smartfuel.ui.blue;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.smartfuel.R;
import com.smartfuel.ui.blue.adapters.BlueFuelGradeViewAdapter;
import com.smartfuel.service.models.forecourt.GradePrice;

import java.util.ArrayList;

public class BlueGradeSelectFragment extends Fragment implements BlueFuelGradeViewAdapter.ItemClickListener {
    private final int tintColor;
    private final ArrayList<GradePrice> grades;
    private final String gradeColors;

    private BlueFuelGradeViewAdapter adapter;
    private BlueFuelGradeViewAdapter.ItemClickListener listener;

    public BlueGradeSelectFragment(int tintColor, ArrayList<GradePrice> grades, String gradeColors) {
        this.tintColor = tintColor;
        this.grades = grades;
        this.gradeColors = gradeColors == null ? "" : gradeColors;
    }

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_blue_grade_select, container, false);

        TextView title = view.findViewById(R.id.txtSelectGrade);
        title.setText("Select grade");
        title.setTextColor(tintColor);

        RecyclerView recyclerView = view.findViewById(R.id.recyclerGrades);
        int span = Math.max(1, Math.min(4, grades == null ? 1 : grades.size()));
        recyclerView.setLayoutManager(new GridLayoutManager(getContext(), span));

        adapter = new BlueFuelGradeViewAdapter(getContext(), grades, gradeColors);
        adapter.setClickListener(this);
        recyclerView.setAdapter(adapter);

        return view;
    }

    @Override
    public void onItemClick(View param1View, int position) {
        if (listener != null) listener.onItemClick(param1View, position);
    }

    public void setOnItemClickListener(BlueFuelGradeViewAdapter.ItemClickListener listener) {
        this.listener = listener;
    }
}

