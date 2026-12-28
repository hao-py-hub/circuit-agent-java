package com.analog.circuit.simulation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.UUID;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.time.Instant;

public interface SimulationTaskMapper extends BaseMapper<SimulationTask> {
    @Select("SELECT * FROM simulation_task WHERE id = #{id} FOR UPDATE")
    SimulationTask selectForUpdate(@Param("id") UUID id);

    @Update("UPDATE simulation_task SET status = 'FAILED', "
            + "error_message = 'Worker stopped before recording a result', "
            + "completed_at = #{now}, updated_at = #{now} "
            + "WHERE status = 'RUNNING' AND started_at < #{deadline}")
    int failExpired(@Param("deadline") Instant deadline, @Param("now") Instant now);
}
