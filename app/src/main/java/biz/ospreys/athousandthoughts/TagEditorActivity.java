package biz.ospreys.athousandthoughts;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TagEditorActivity extends AppCompatActivity {

    private AutoCompleteTextView tagNameInput;
    private EditText tagNameOutput;
    private TextView tagList;
    private TagDao tagDao;
    private final List<Tag> latestTags = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.tag_settings);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.tag_setting_root), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        tagNameInput = findViewById(R.id.tagTextAuto);
        tagNameOutput = findViewById(R.id.newTagText);
        tagList = findViewById(R.id.tagList);

        Button addTagButton = findViewById(R.id.createTagButton);
        Button editTagButton = findViewById(R.id.editTagButton);
        Button removeTagButton = findViewById(R.id.removeTagButton);
        Button backButton = findViewById(R.id.backButton);

        tagNameInput.setThreshold(1);

        GalleryDatabase database = GalleryDatabase.getDatabase(this);
        tagDao = database.tagDao();

        tagDao.getAllTags().observe(this, tags -> {
            latestTags.clear();
            if (tags != null) {
                latestTags.addAll(tags);
            }
            updateTagView(latestTags);
            updateSuggestions(latestTags);
        });

        addTagButton.setOnClickListener(view -> {
            String potTag = tagNameInput.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (potTag.isEmpty()) {
                tagNameInput.setError(getString(R.string.tag_name_required));
                return;
            }
            for (Tag tag : latestTags) {
                if (tag.getName().equalsIgnoreCase(potTag)) {
                    tagNameInput.setError(getString(R.string.dup_tag));
                    return;
                }
            }
            executor.execute(() -> tagDao.insertTagIfAbsent(new Tag(potTag)));
            tagNameInput.setText("");
        });

        editTagButton.setOnClickListener(view -> {
            String potTag = tagNameInput.getText().toString().trim().toLowerCase(Locale.ROOT);
            String newPotTag = tagNameOutput.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (potTag.isEmpty()) {
                tagNameInput.setError(getString(R.string.tag_name_required));
                return;
            }
            if (newPotTag.isEmpty()) {
                tagNameOutput.setError(getString(R.string.tag_name_required));
                return;
            }

            Tag tagToEdit = findTagByName(potTag);
            if (tagToEdit == null) {
                tagNameInput.setError(getString(R.string.tag_not_found));
                return;
            }

            for (Tag tag : latestTags) {
                if (tag.getName().equalsIgnoreCase(newPotTag) && tag.getId() != tagToEdit.getId()) {
                    tagNameOutput.setError(getString(R.string.dup_tag));
                    return;
                }
            }

            final Tag targetTag = tagToEdit;
            executor.execute(() -> {
                targetTag.setName(newPotTag);
                tagDao.updateTag(targetTag);
            });
            tagNameInput.setText("");
            tagNameOutput.setText("");
        });

        removeTagButton.setOnClickListener(view -> {
            String potTag = tagNameInput.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (potTag.isEmpty()) {
                tagNameInput.setError(getString(R.string.tag_name_required));
                return;
            }

            Tag tagToRemove = findTagByName(potTag);
            if (tagToRemove == null) {
                tagNameInput.setError(getString(R.string.tag_not_found));
                return;
            }

            final Tag targetTag = tagToRemove;
            executor.execute(() -> tagDao.deleteTag(targetTag));
            tagNameInput.setText("");
        });

        backButton.setOnClickListener(view -> finish());
    }

    private Tag findTagByName(String name) {
        for (Tag tag : latestTags) {
            if (tag.getName().equalsIgnoreCase(name)) {
                return tag;
            }
        }
        return null;
    }

    private void updateTagView(List<Tag> tags) {
        if (tags == null || tags.isEmpty()) {
            tagList.setText(R.string.no_tags_yet);
            return;
        }
        StringBuilder result = new StringBuilder();
        for (Tag tag : tags) {
            if (result.length() > 0) {
                result.append('\n');
            }
            result.append(tag.getName());
        }
        tagList.setText(result.toString());
    }

    private void updateSuggestions(List<Tag> tags) {
        List<String> suggestions = new ArrayList<>();
        for (Tag tag : tags) {
            suggestions.add(tag.getName());
        }
        tagNameInput.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, suggestions));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
