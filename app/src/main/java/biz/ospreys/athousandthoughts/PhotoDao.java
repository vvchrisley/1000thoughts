package biz.ospreys.athousandthoughts;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface PhotoDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertPhoto(Photo photo);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertPhotos(List<Photo> photos);

    @Update
    void updatePhoto(Photo photo);

    @Delete
    void deletePhoto(Photo photo);

    @Query("SELECT * FROM photos ORDER BY uri ASC")
    LiveData<List<Photo>> getAllPhotos();

    @Query("SELECT COUNT(*) FROM photos")
    int getPhotoCount();

    @Query("SELECT COUNT(*) FROM photos")
    LiveData<Integer> getPhotoCountLiveData();

    @Query("SELECT * FROM photos WHERE uri = :uri LIMIT 1")
    LiveData<Photo> getPhotoByUri(String uri);

    @Query("SELECT DISTINCT photos.* FROM photos "
            + "INNER JOIN photo_tags ON photos.uri = photo_tags.photoUri "
            + "INNER JOIN tags ON photo_tags.tagId = tags.id "
            + "WHERE tags.name = :tagName ORDER BY photos.uri ASC")
    LiveData<List<Photo>> getPhotosByTag(String tagName);

    @Query("SELECT photos.* FROM photos "
            + "INNER JOIN photo_tags ON photos.uri = photo_tags.photoUri "
            + "INNER JOIN tags ON photo_tags.tagId = tags.id "
            + "WHERE tags.name IN (:tagNames) "
            + "GROUP BY photos.uri "
            + "HAVING COUNT(DISTINCT tags.name) = :tagCount "
            + "ORDER BY photos.uri ASC")
    LiveData<List<Photo>> getPhotosForTags(List<String> tagNames, int tagCount);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void addTagToPhoto(PhotoTag photoTag);

    @Query("DELETE FROM photo_tags WHERE photoUri = :photoUri AND tagId = :tagId")
    void removeTagFromPhoto(String photoUri, long tagId);

    @Query("DELETE FROM photo_tags WHERE photoUri = :photoUri AND tagId IN "
            + "(SELECT id FROM tags WHERE name = :tagName)")
    void removeTagFromPhotoByName(String photoUri, String tagName);

    @Query("SELECT tags.* FROM tags "
            + "INNER JOIN photo_tags ON tags.id = photo_tags.tagId "
            + "WHERE photo_tags.photoUri = :photoUri ORDER BY tags.name ASC")
    LiveData<List<Tag>> getTagsForPhoto(String photoUri);
}