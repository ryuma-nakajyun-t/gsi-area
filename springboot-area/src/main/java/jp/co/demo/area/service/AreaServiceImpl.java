package jp.co.demo.area.service;

import java.util.List;

import org.springframework.stereotype.Service;

import jp.co.demo.area.entity.Area;
import jp.co.demo.area.repository.AreaRepository;

@Service
public class AreaServiceImpl implements AreaService {

    private final AreaRepository areaRepository;

    public AreaServiceImpl(AreaRepository areaRepository) {
        this.areaRepository = areaRepository;
    }

    @Override
    public List<Area> findLatestSurvey() {
        return areaRepository.findLatestSurvey();
    }
}
