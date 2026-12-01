package biz.ospreys.athousandthoughts;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PhotoDetailActivity extends AppCompatActivity {
    public static final String EXTRA_URI = "extra_photo_uri";

    private String uri;
    private ChipGroup tagGroup;
    private AutoCompleteTextView tagInput;
    private TextView noTags;

    private GalleryDatabase database;
    private final List<Tag> currentPhotoTags = new ArrayList<>();
    private final List<Tag> allSystemTags = new ArrayList<>();

    private static final ExecutorService DATABASE_EXECUTOR =
            Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_photo_detail);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        uri = getIntent().getStringExtra(EXTRA_URI);
        if (uri == null) { finish(); return; }

        Glide.with(this).load(Uri.parse(uri)).into((ImageView) findViewById(R.id.photo));

        database = GalleryDatabase.getDatabase(this);

        tagGroup = findViewById(R.id.tagGroup);
        tagInput = findViewById(R.id.tagInput);
        noTags = findViewById(R.id.noTags);

        tagInput.setThreshold(1);
        tagInput.setOnItemClickListener((p, v, pos, id) -> addTagFromInput());
        tagInput.setOnEditorActionListener((v, actionId, e) -> { addTagFromInput(); return true; });
        findViewById(R.id.addTagButton).setOnClickListener(v -> addTagFromInput());
        findViewById(R.id.doneButton).setOnClickListener(v -> {
            addTagFromInput();
            finish();
        });

        database.photoDao().getTagsForPhoto(uri).observe(this, tags -> {
            currentPhotoTags.clear();
            if (tags != null) {
                currentPhotoTags.addAll(tags);
            }
            renderTagsAndSuggestions();
        });

        database.tagDao().getAllTags().observe(this, tags -> {
            allSystemTags.clear();
            if (tags != null) {
                allSystemTags.addAll(tags);
            }
            renderTagsAndSuggestions();
        });
    }

    private void addTagFromInput() {
        String tag = tagInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (tag.isEmpty()) return;
        tagInput.setText("");
        tagInput.dismissDropDown();

        DATABASE_EXECUTOR.execute(() ->
                database.runInTransaction(() -> {
                    TagDao tagDao = database.tagDao();
                    tagDao.insertTagIfAbsent(new Tag(tag));
                    Long tagId = tagDao.findTagIdByName(tag);
                    if (tagId != null) {
                        database.photoDao().addTagToPhoto(new PhotoTag(uri, tagId));
                    }
                })
        );
    }

    private void removeTag(String tagName) {
        DATABASE_EXECUTOR.execute(() ->
                database.photoDao().removeTagFromPhotoByName(uri, tagName)
        );
    }

    private void renderTagsAndSuggestions() {
        tagGroup.removeAllViews();
        noTags.setVisibility(currentPhotoTags.isEmpty() ? View.VISIBLE : View.GONE);

        Set<String> photoTagNames = new HashSet<>();
        for (Tag tag : currentPhotoTags) {
            String tagName = tag.getName();
            photoTagNames.add(tagName);
            Chip chip = new Chip(this);
            chip.setText(tagName);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> removeTag(tagName));
            tagGroup.addView(chip);
        }

        List<String> suggestions = new ArrayList<>();
        for (Tag tag : allSystemTags) {
            if (!photoTagNames.contains(tag.getName())) {
                suggestions.add(tag.getName());
            }
        }
        tagInput.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, suggestions));
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
