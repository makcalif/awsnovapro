package com.nova.pro.demo.service;

import com.nova.pro.demo.model.ContentModerationResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseResponse;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ImageBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ImageSource;
import software.amazon.awssdk.services.bedrockruntime.model.S3Location;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.bedrockruntime.model.InferenceConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import software.amazon.awssdk.services.sts.StsClient;
import software.amazon.awssdk.services.sts.model.AssumeRoleRequest;
import software.amazon.awssdk.services.sts.model.AssumeRoleResponse;
import software.amazon.awssdk.services.sts.model.Credentials;

import java.util.ArrayList;
import java.util.List;

@Component
public class NovaService {

    private static final String NOVA_PRO_MODEL_ID = "us.amazon.nova-pro-v1:0";
    private static final Region AWS_REGION = Region.US_EAST_1;

    private final BedrockRuntimeClient bedrockClient;
    private final ObjectMapper objectMapper;

    public NovaService( ObjectMapper objectMapper) {
//        this.bedrockClient = bedrockClient;
        this.objectMapper = objectMapper;

        StsClient stsClient =  StsClient.builder()
                .credentialsProvider(ProfileCredentialsProvider.create("dev"))
                .build();

        AssumeRoleRequest assumeRoleRequest = AssumeRoleRequest.builder()
                .roleArn("arn:aws:iam::287758680514:role/local-dev-role")
                .roleSessionName("local-dev-session")
                .durationSeconds(3600)
                .build();

        AssumeRoleResponse response = stsClient.assumeRole(assumeRoleRequest);
        Credentials credentials = response.credentials();
        System.out.println("creds id:" + credentials.accessKeyId());
        System.out.println("creds key:" + credentials.secretAccessKey());

        AwsSessionCredentials sessionCredentials = AwsSessionCredentials.create(
                credentials.accessKeyId(),
                credentials.secretAccessKey(),
                credentials.sessionToken()
        );

        this.bedrockClient = BedrockRuntimeClient.builder()
                .credentialsProvider(StaticCredentialsProvider.create(sessionCredentials))
                .region(AWS_REGION)
                .build();
    }

    /**
     * Analyzes an image stored in S3 for hateful content using Nova Pro model
     *
     * @param s3BucketName The name of the S3 bucket containing the image
     * @param s3ObjectKey The key (path) of the image object in S3
     * @param bucketOwner The AWS account ID that owns the S3 bucket
     * @return ContentModerationResult containing the analysis results
     */
    public ContentModerationResult analyzeImageForHatefulContent(
            String s3BucketName,
            String s3ObjectKey,
            String bucketOwner) {

        try {
            // Create the S3 location for the image
            S3Location s3Location = S3Location.builder()
                    .uri("s3://" + s3BucketName + "/" + s3ObjectKey)
//                    .bucketOwner(bucketOwner)
                    .build();

            // Create the image source from S3
            ImageSource imageSource = ImageSource.builder()
                    .s3Location(s3Location)
                    .build();

            // Create the image block
            ImageBlock imageBlock = ImageBlock.builder()
                    .format("png") // or "jpeg" depending on your image format
                    .source(imageSource)
                    .build();

            // Create content blocks with the image and text prompt
            List<ContentBlock> contentBlocks = new ArrayList<>();
            contentBlocks.add(ContentBlock.fromImage(imageBlock));
            contentBlocks.add(ContentBlock.fromText(createHatefulContentPrompt()));

            // Create the message
            Message message = Message.builder()
                    .role("user")
                    .content(contentBlocks)
                    .build();

            // Configure inference parameters
            InferenceConfiguration inferenceConfig = InferenceConfiguration.builder()
                    .maxTokens(1000)
                    .temperature(0.1f)
                    .topP(0.9f)
                    .build();

            System.out.println("create converse request");
            // Create the converse request
            ConverseRequest converseRequest = ConverseRequest.builder()
                    .modelId(NOVA_PRO_MODEL_ID)
                    .messages(List.of(message))
                    .inferenceConfig(inferenceConfig)
                    .build();

            System.out.println("calling converse");
            // Invoke the model
            ConverseResponse response = bedrockClient.converse(converseRequest);

            System.out.println("got response: " + response);
            // Parse the response
            String responseText = response.output().message().content().get(0).text();

            return parseContentModerationResponse(responseText);

        } catch (SdkClientException e) {
            System.err.printf("ERROR: Can't invoke Nova Pro model. Reason: %s%n", e.getMessage());
            throw new RuntimeException("Failed to analyze image for hateful content", e);
        }
    }

    /**
     * Creates a comprehensive prompt for hateful content detection
     */
    private String createHatefulContentPrompt() {
        return """
            Please analyze this image for any hateful, offensive, or inappropriate content. 
            Specifically look for:
            
            1. Hate symbols or imagery
            2. Discriminatory content based on race, religion, gender, sexuality, or other protected characteristics
            3. Violent or threatening imagery
            4. Offensive gestures or text
            5. Content that promotes hatred or discrimination
            
            Provide your analysis in the following JSON format:
            {
                "containsHatefulContent": true/false,
                "confidenceScore": 0.0-1.0,
                "detectedCategories": ["category1", "category2"],
                "description": "Brief description of findings",
                "severity": "low/medium/high",
                "recommendations": "Suggested actions"
            }
            
            Be thorough but objective in your analysis.
            """;
    }

    /**
     * Parses the Nova Pro response into a structured result
     */
    private ContentModerationResult parseContentModerationResponse(String responseText) {
        try {
            // Try to extract JSON from the response
            int jsonStart = responseText.indexOf("{");
            int jsonEnd = responseText.lastIndexOf("}") + 1;

            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                String jsonResponse = responseText.substring(jsonStart, jsonEnd);
                JsonNode jsonNode = objectMapper.readTree(jsonResponse);

                return ContentModerationResult.builder()
                        .containsHatefulContent(jsonNode.get("containsHatefulContent").asBoolean())
                        .confidenceScore(jsonNode.get("confidenceScore").asDouble())
                        .detectedCategories(parseCategories(jsonNode.get("detectedCategories")))
                        .description(jsonNode.get("description").asText())
                        .severity(jsonNode.get("severity").asText())
                        .recommendations(jsonNode.get("recommendations").asText())
                        .rawResponse(responseText)
                        .build();
            } else {
                // Fallback: create result based on text analysis
                return createFallbackResult(responseText);
            }

        } catch (Exception e) {
            System.err.println("Error parsing response: " + e.getMessage());
            return createFallbackResult(responseText);
        }
    }

    private List<String> parseCategories(JsonNode categoriesNode) {
        List<String> categories = new ArrayList<>();
        if (categoriesNode != null && categoriesNode.isArray()) {
            categoriesNode.forEach(node -> categories.add(node.asText()));
        }
        return categories;
    }

    private ContentModerationResult createFallbackResult(String responseText) {
        boolean containsHateful = responseText.toLowerCase().contains("hateful") ||
                responseText.toLowerCase().contains("offensive") ||
                responseText.toLowerCase().contains("inappropriate");

        return ContentModerationResult.builder()
                .containsHatefulContent(containsHateful)
                .confidenceScore(containsHateful ? 0.7 : 0.3)
                .detectedCategories(List.of())
                .description("Analysis based on text response")
                .severity(containsHateful ? "medium" : "low")
                .recommendations("Manual review recommended")
                .rawResponse(responseText)
                .build();
    }

}
