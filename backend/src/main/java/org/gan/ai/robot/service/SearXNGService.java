package org.gan.ai.robot.service;

import org.gan.ai.robot.model.vo.dto.SearchResultDTO;

import java.util.List;

public interface SearXNGService {

    List<SearchResultDTO> search(String query);
}
