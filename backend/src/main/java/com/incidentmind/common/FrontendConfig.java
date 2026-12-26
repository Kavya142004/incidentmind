package com.incidentmind.common;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Sends the built React files. An unknown path gets index.html, because React chooses the page. */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

    private final String folder;

    public FrontendConfig(AppSettings settings) {
        folder = settings.staticDir();
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        if (folder != null && !folder.isBlank()) {
            registry.addViewController("/").setViewName("forward:/index.html");
        }
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (folder == null || folder.isBlank()) {
            return; // in development Vite sends the files
        }
        String place = Path.of(folder).toUri().toString();
        // Vite puts a hash in these names, so browsers can keep them forever
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(place + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(place)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource location) throws IOException {
                        if (path.startsWith("api/")) {
                            return null;
                        }
                        Resource file = super.getResource(path, location);
                        return file != null ? file : super.getResource("index.html", location);
                    }
                });
    }
}
