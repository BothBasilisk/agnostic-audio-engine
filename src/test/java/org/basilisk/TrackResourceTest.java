package org.basilisk;

import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import java.util.List;
import java.util.UUID;

@QuarkusTest
@QuarkusTestResource(MockDspWorkerResource.class)
public class TrackResourceTest {
	@Test
	public void testCreateTrackSuccess() {
		String requestJson = """
				{
					"artist": "Test Artist",
				    "title": "Test Title",
				    "songPath": "http://minio:9000/audio-catalog/test.mp3"
				}
			""";
		
		given()
			.contentType(ContentType.JSON)
			.body(requestJson)
		.when()
			.post("/api/tracks")
        .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("artist", is("Test Artist"))
            .body("title", is("Test Title"));
	}
	
	@Test
    public void testCreateTrackValidationFailure() {
        String invalidJson = """
            {
                "artist": "Test Artist",
                "title": "Test Title",
                "songPath": "ciao_non_sono_un_url"
            }
        """;

        given()
            .contentType(ContentType.JSON)
            .body(invalidJson)
        .when()
            .post("/api/tracks")
        .then()
            .statusCode(400)
            .body("code", is("VALIDATION_ERROR"));
    }

	private String createTrack(String title, String fileName) {
		String json = """
				{
					"artist": "Similarity Artist",
					"title": "%s",
					"songPath": "http://minio:9000/audio-catalog/%s"
				}
			""".formatted(title, fileName);
		
		return given()
			.contentType(ContentType.JSON)
			.body(json)
		.when()
			.post("/api/tracks")
		.then()
			.statusCode(201)
			.extract().path("id");
	}
	
	@Test
	public void testSimilarTracksHonorsLimitAndOrdering() {
		String sourceId = createTrack("Source", "source.mp3");
		createTrack("Twin 1", "twin1.mp3");
		createTrack("Twin 2", "twin2.mp3");
		String oppositeId = createTrack("Opposite", "opposite.mp3");
		
		// limit is respected and the closest tracks come first
		given()
		.when()
			.get("/api/tracks/{id}/similar?limit=2", sourceId)
		.then()
			.statusCode(200)
			.body("$", hasSize(2))
			.body("id", not(hasItem(sourceId)))
			.body("id", not(hasItem(oppositeId)))
			.body("[0].title", notNullValue());
		
		// with a large limit, the source is excluded and the opposite track is the last result
		List<String> ids = given()
		.when()
			.get("/api/tracks/{id}/similar?limit=100", sourceId)
		.then()
			.statusCode(200)
			.body("$", hasSize(lessThanOrEqualTo(100)))
			.body("id", not(hasItem(sourceId)))
			.extract().jsonPath().getList("id", String.class);
		
		org.junit.jupiter.api.Assertions.assertEquals(oppositeId, ids.get(ids.size() - 1));
	}
	
	@Test
	public void testSimilarTracksDefaultLimit() {
		String sourceId = createTrack("Default Source", "default-source.mp3");
		for (int i = 0; i < 6; i++) {
			createTrack("Default Twin " + i, "default-twin" + i + ".mp3");
		}
		
		given()
		.when()
			.get("/api/tracks/{id}/similar", sourceId)
		.then()
			.statusCode(200)
			.body("$", hasSize(5));
	}
	
	@Test
	public void testSimilarTracksInvalidLimit() {
		String sourceId = createTrack("Limit Source", "limit-source.mp3");
		
		given()
		.when()
			.get("/api/tracks/{id}/similar?limit=0", sourceId)
		.then()
			.statusCode(400)
			.body("code", is("VALIDATION_ERROR"));
	}
	
	@Test
	public void testSimilarTracksNotFound() {
		given()
		.when()
			.get("/api/tracks/{id}/similar", UUID.randomUUID())
		.then()
			.statusCode(404)
			.body("code", is("NOT_FOUND"));
	}
}
