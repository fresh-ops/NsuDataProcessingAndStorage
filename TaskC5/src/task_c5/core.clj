(ns task-c5.core)

(import '[java.util.concurrent CyclicBarrier BrokenBarrierException])

(def eat-attempts (atom 0))

(defn fork [id]
  {:id id,
   :used-counter (ref 0)
   :available (ref true)})

(defn take-forks [left right barrier]
  (loop [] 
    (if (dosync 
          (print (str "try take forks: " (:id left) ", " (:id right) "\n"))
          (ensure (:available left))
          (ensure (:available right))
          (.await barrier)
          (when (and @(:available left) 
                     @(:available right)) 
            (alter (:available left) not) 
            (alter (:available right) not) 
            (alter (:used-counter left) inc) 
            (alter (:used-counter right) inc) 
            true)) 
      true 
      (recur))))

(defn release-forks [left right]
  (dosync
    (ensure (:available left))
    (ensure (:available right))
    (alter (:available left) not)
    (alter (:available right) not)
    true))

(defn philosopher [id left-fork right-fork dining-time thinking-time]
  {:id id
   :left-fork left-fork
   :right-fork right-fork
   :dining-time dining-time
   :thinking-time thinking-time})

(defn eat [phil food barrier]
  (when (pos? @food)
    (take-forks (:left-fork phil)
                (:right-fork phil)
                barrier)
    (print (str "took forks: " (:id (:left-fork phil)) ", " (:id (:right-fork phil)) "\n"))
    (dosync 
      (print "new eat attempt\n")
      (swap! eat-attempts inc)
      (Thread/sleep (:dining-time phil))
      (ensure food)
      (alter food dec))
    (release-forks (:left-fork phil)
                   (:right-fork phil))))

(defn dine [phil food barrier]
  (future
    (try
      (while (and (pos? @food) (not (.isBroken barrier)))
        (print (str "new round for phil " (:id phil) "\n"))
        (Thread/sleep (:thinking-time phil))
        (eat phil food barrier))
        (catch BrokenBarrierException _ nil)
        (catch Exception _ (print "Exception!\n")))
    (when (not (.isBroken barrier)) (.reset barrier))
    (print "Done\n")))

(defn cyclic-pairs [lst]
  (partition 2 1 (concat lst [(first lst)])))

(defn start-dinner [number init-food dining-time thinking-time barrier-number]
  (reset! eat-attempts 0)
  (let [food (ref init-food)
        forks (mapv fork (range number))
        barrier (CyclicBarrier. barrier-number #(println "arrived barrier. attempts: " @eat-attempts))]
    (->> forks
         (cyclic-pairs)
         (map (fn [[left right]] 
                (philosopher (:id left) left right dining-time thinking-time)))
         (mapv #(dine % food barrier))
         (doall)
         (run! deref))
    (map #(hash-map :id (:id %), :used @(:used-counter %)) forks)))
