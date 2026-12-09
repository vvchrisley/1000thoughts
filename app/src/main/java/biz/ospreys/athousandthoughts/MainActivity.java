package biz.ospreys.athousandthoughts;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.lifecycle.LiveData;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private PhotoAdapter adapter;
    private ChipGroup tagChips;
    private View tagScroll;
    private TextView emptyMessage, countText;
    private final Set<String> selectedTags = new LinkedHashSet<>();
    private final List<String> allTagNames = new ArrayList<>();
    private String tagQuery = "";
    private int totalPhotoCount = 0;
    private boolean isPickerMode = false;

    private GalleryDatabase database;
    private LiveData<List<Photo>> currentPhotosLiveData;

    private static final ExecutorService DATABASE_EXECUTOR =
            Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String[]> pickPhotos = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                List<Photo> photosToInsert = new ArrayList<>();
                for (Uri u : uris) {
                    try {
                        getContentResolver().takePersistableUriPermission(
                                u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        photosToInsert.add(new Photo(u.toString()));
                    } catch (SecurityException ignored) { }
                }
                if (!photosToInsert.isEmpty()) {
                    DATABASE_EXECUTOR.execute(() ->
                            database.photoDao().insertPhotos(photosToInsert)
                    );
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setSupportActionBar(findViewById(R.id.toolbar));

        String action = getIntent() != null ? getIntent().getAction() : null;
        isPickerMode = Intent.ACTION_GET_CONTENT.equals(action) || Intent.ACTION_PICK.equals(action);

        if (isPickerMode && getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle("Select a photo");
        }

        database = GalleryDatabase.getDatabase(this);

        countText = findViewById(R.id.countText);
        emptyMessage = findViewById(R.id.emptyMessage);
        tagChips = findViewById(R.id.tagChips);
        tagScroll = findViewById(R.id.tagScroll);

        RecyclerView recycler = findViewById(R.id.recycler);
        adapter = new PhotoAdapter(this::onPhotoClick);
        recycler.setLayoutManager(new GridLayoutManager(this, 3));
        recycler.setAdapter(adapter);

        findViewById(R.id.addFab).setOnClickListener(
                v -> pickPhotos.launch(new String[]{"image/*"}));

        ((EditText) findViewById(R.id.searchInput)).addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                tagQuery = s.toString().trim().toLowerCase(Locale.ROOT);
                rebuildChips();
            }
        });

        database.tagDao().getAllTags().observe(this, tags -> {
            allTagNames.clear();
            if (tags != null) {
                for (Tag tag : tags) {
                    allTagNames.add(tag.getName());
                }
            }
            selectedTags.retainAll(allTagNames);
            rebuildChips();
            updatePhotosObservation();
        });

        database.photoDao().getPhotoCountLiveData().observe(this, count -> {
            totalPhotoCount = count != null ? count : 0;
            updateEmptyState(adapter.getItemCount());
        });

        updatePhotosObservation();
    }

    private void updatePhotosObservation() {
        if (currentPhotosLiveData != null) {
            currentPhotosLiveData.removeObservers(this);
        }

        if (selectedTags.isEmpty()) {
            currentPhotosLiveData = database.photoDao().getAllPhotos();
        } else {
            currentPhotosLiveData = database.photoDao().getPhotosForTags(
                    new ArrayList<>(selectedTags), selectedTags.size());
        }

        currentPhotosLiveData.observe(this, photos -> {
            List<String> uris = new ArrayList<>();
            if (photos != null) {
                for (Photo photo : photos) {
                    uris.add(photo.getUri());
                }
            }
            adapter.submitList(uris);
            countText.setText(uris.size() + (uris.size() == 1 ? " photo" : " photos"));
            updateEmptyState(uris.size());
        });
    }

    private void updateEmptyState(int visiblePhotoCount) {
        if (totalPhotoCount == 0) {
            emptyMessage.setText("No photos yet. Tap \"Add photos\" to choose some.");
        } else if (visiblePhotoCount == 0) {
            emptyMessage.setText("No photos have all of the selected tags.");
        }
        emptyMessage.setVisibility(visiblePhotoCount == 0 ? View.VISIBLE : View.GONE);
    }

    private void rebuildChips() {
        tagChips.removeAllViews();
        for (String tag : allTagNames) {
            boolean selected = selectedTags.contains(tag);
            if (!selected && !tag.contains(tagQuery)) continue;   // search narrows the list
            Chip chip = new Chip(this);
            chip.setText(tag);
            chip.setCheckable(true);
            chip.setChecked(selected);
            chip.setOnCheckedChangeListener((b, checked) -> {
                if (checked) selectedTags.add(tag); else selectedTags.remove(tag);
                updatePhotosObservation();
            });
            tagChips.addView(chip);
        }
        tagScroll.setVisibility(tagChips.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private void onPhotoClick(String uri) {
        if (isPickerMode) {
            Uri uriObj = Uri.parse(uri);
            Uri resultUri;
            if ("file".equals(uriObj.getScheme()) && uriObj.getPath() != null) {
                File file = new File(uriObj.getPath());
                try {
                    resultUri = FileProvider.getUriForFile(
                            this, getPackageName() + ".fileprovider", file);
                } catch (Exception ignored) {
                    resultUri = uriObj;
                }
            } else {
                resultUri = uriObj;
            }
            Intent resultIntent = new Intent();
            resultIntent.setData(resultUri);
            resultIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            setResult(RESULT_OK, resultIntent);
            finish();
        } else {
            openDetail(uri);
        }
    }

    private void openDetail(String uri) {
        Intent i = new Intent(this, PhotoDetailActivity.class);
        i.putExtra(PhotoDetailActivity.EXTRA_URI, uri);
        startActivity(i);
    }

    private void openTagManager() {
        Intent i = new Intent(this, TagEditorActivity.class);
        startActivity(i);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_manage_tags) {
            openTagManager();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
